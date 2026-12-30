package com.webris.ris.service;

import com.webris.ris.dto.request.BillingRequest;
import com.webris.ris.dto.response.BillingResponse;
import com.webris.ris.entity.Billing;
import com.webris.ris.entity.Study;
import com.webris.ris.entity.User;
import com.webris.ris.enums.PaymentStatus;
import com.webris.ris.enums.StudyStatus;
import com.webris.ris.exception.ResourceNotFoundException;
import com.webris.ris.repository.BillingRepository;
import com.webris.ris.repository.StudyRepository;
import com.webris.ris.repository.UserRepository;
import com.webris.ris.security.StudyAccessGuard;
import com.webris.ris.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Service
@RequiredArgsConstructor
public class BillingService {

    private final BillingRepository billingRepository;
    private final StudyRepository studyRepository;
    private final UserRepository userRepository;
    private final StudyAccessGuard accessGuard;

    @Transactional
    public BillingResponse createBilling(BillingRequest request, UserPrincipal caller) {
        Study study = studyRepository.findById(request.getStudyId())
                .orElseThrow(() -> new ResourceNotFoundException("Study", "id", request.getStudyId()));
        accessGuard.check(study, caller);

        if (billingRepository.findByStudyId(study.getId()).isPresent()) {
            throw new IllegalArgumentException("Billing already exists for this study");
        }

        User createdBy = userRepository.findById(caller.getId()).orElse(null);
        return toResponse(createForStudy(study, request.getAmount(), request.getDiscount(), request.getTax(),
                request.getPaymentMode(), request.getNotes(), createdBy));
    }

    /**
     * Saves a paid invoice for the study and moves it to READY_FOR_SCAN.
     * Shared by the Billing page and by study creation (same transaction as the study).
     */
    @Transactional
    public Billing createForStudy(Study study, BigDecimal amount, BigDecimal discountIn, BigDecimal taxIn,
                                  String paymentMode, String notes, User createdBy) {
        if (amount == null || amount.signum() < 0) {
            throw new IllegalArgumentException("Amount must be zero or more");
        }
        BigDecimal discount = discountIn != null ? discountIn : BigDecimal.ZERO;
        BigDecimal tax = taxIn != null ? taxIn : BigDecimal.ZERO;
        BigDecimal netAmount = amount.subtract(discount).add(tax);
        if (netAmount.signum() < 0) {
            throw new IllegalArgumentException("Discount cannot be more than the amount");
        }
        if (billingRepository.findByStudyId(study.getId()).isPresent()) {
            throw new IllegalArgumentException("Billing already exists for this study");
        }

        String invoiceNo = generateInvoiceNo();
        Billing billing = Billing.builder()
                .study(study)
                .invoiceNo(invoiceNo)
                .testName(study.getStudyDescription())
                .amount(amount)
                .discount(discount)
                .tax(tax)
                .netAmount(netAmount)
                .paymentStatus(PaymentStatus.PAID)
                .paymentMode(paymentMode)
                .paymentDate(LocalDateTime.now())
                .notes(notes)
                .createdBy(createdBy)
                .build();
        billing = billingRepository.save(billing);

        study.setStatus(StudyStatus.READY_FOR_SCAN);
        studyRepository.save(study);
        return billing;
    }

    /** All invoices of a center, newest first. */
    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<BillingResponse> listForCenter(
            Long centerId, org.springframework.data.domain.Pageable pageable) {
        return billingRepository.findPageByCenterId(centerId, pageable).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<BillingResponse> listForCenter(
            Long centerId, org.springframework.data.domain.Pageable pageable, BranchService.Scope scope) {
        if (scope == null) return listForCenter(centerId, pageable);
        return billingRepository.findPageByCenterAndBranch(centerId, scope.branchId(), scope.includeUnassigned(), pageable)
                .map(this::toResponse);
    }

    public BillingResponse getBillingByStudy(Long studyId, UserPrincipal caller) {
        Billing billing = billingRepository.findByStudyId(studyId)
                .orElseThrow(() -> new ResourceNotFoundException("Billing", "studyId", studyId));
        accessGuard.check(billing.getStudy(), caller);
        return toResponse(billing);
    }

    private String generateInvoiceNo() {
        String date = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        long count = billingRepository.count() + 1;
        // Skip numbers already taken (a deleted bill lowers the count)
        String no = String.format("INV%s%04d", date, count);
        while (billingRepository.findByInvoiceNo(no).isPresent()) {
            no = String.format("INV%s%04d", date, ++count);
        }
        return no;
    }

    public BillingResponse toResponse(Billing b) {
        return BillingResponse.builder()
                .id(b.getId())
                .studyId(b.getStudy().getId())
                .labNo(b.getStudy().getLabNo())
                .patientName(b.getStudy().getPatient() != null ? b.getStudy().getPatient().getFullName() : null)
                .patientCode(b.getStudy().getPatient() != null ? b.getStudy().getPatient().getPatientCode() : null)
                .studyDescription(b.getStudy().getStudyDescription())
                .branchName(b.getStudy().getBranch() != null ? b.getStudy().getBranch().getName() : null)
                .invoiceNo(b.getInvoiceNo())
                .testName(b.getTestName())
                .amount(b.getAmount())
                .discount(b.getDiscount())
                .tax(b.getTax())
                .netAmount(b.getNetAmount())
                .paymentStatus(b.getPaymentStatus())
                .paymentMode(b.getPaymentMode())
                .paymentDate(b.getPaymentDate())
                .notes(b.getNotes())
                .createdAt(b.getCreatedAt())
                .build();
    }
}
