package com.webris.ris.service;

import com.webris.ris.dto.request.StudyRequest;
import com.webris.ris.dto.response.BillingResponse;
import com.webris.ris.dto.response.StudyResponse;
import com.webris.ris.entity.*;
import com.webris.ris.enums.Role;
import com.webris.ris.enums.StudyStatus;
import com.webris.ris.exception.ResourceNotFoundException;
import com.webris.ris.repository.*;
import com.webris.ris.security.StudyAccessGuard;
import com.webris.ris.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class StudyService {

    private final StudyRepository studyRepository;
    private final PatientRepository patientRepository;
    private final CenterRepository centerRepository;
    private final UserRepository userRepository;
    private final BillingRepository billingRepository;
    private final OrthancService orthancService;
    private final StudyAccessGuard accessGuard;
    private final PlanService planService;
    private final BillingService billingService;
    private final BranchService branchService;

    @Transactional
    public StudyResponse createStudy(StudyRequest request, Long centerId, Long userId) {
        return createStudy(request, centerId, userId, null);
    }

    /** forcedBranchId: the caller's own branch when they are bound to one. */
    @Transactional
    public StudyResponse createStudy(StudyRequest request, Long centerId, Long userId, Long forcedBranchId) {
        Patient patient = patientRepository.findById(request.getPatientId())
                .orElseThrow(() -> new ResourceNotFoundException("Patient", "id", request.getPatientId()));
        if (patient.getCenter() == null || !patient.getCenter().getId().equals(centerId)) {
            throw new AccessDeniedException("Patient does not belong to your center");
        }
        Center center = centerRepository.findById(centerId)
                .orElseThrow(() -> new ResourceNotFoundException("Center", "id", centerId));
        planService.assertCanCreateStudy(center);
        var branch = branchService.branchForStudy(center, forcedBranchId != null ? forcedBranchId : request.getBranchId());
        User createdBy = userRepository.findById(userId).orElse(null);

        String labNo = generateLabNo(centerId);
        Study study = Study.builder()
                .labNo(labNo)
                .patient(patient)
                .center(center)
                .branch(branch)
                .studyDescription(request.getStudyDescription())
                .modality(request.getModality())
                .bodyPart(request.getBodyPart())
                .clinicalHistory(request.getClinicalHistory())
                .referringDoctor(request.getReferringDoctor())
                .accessionNumber(labNo)
                .status(StudyStatus.REGISTERED)
                .createdBy(createdBy)
                .build();
        study = studyRepository.save(study);

        // Bill in the same transaction: if billing fails, the study is not created either
        if (request.getBilling() != null) {
            var b = request.getBilling();
            billingService.createForStudy(study, b.getAmount(), b.getDiscount(), b.getTax(),
                    b.getPaymentMode(), b.getNotes(), createdBy);
        }
        return toResponse(study);
    }

    public Page<StudyResponse> getStudies(Long centerId, StudyStatus status, Pageable pageable) {
        return getStudies(centerId, status, pageable, null);
    }

    public Page<StudyResponse> getStudies(Long centerId, StudyStatus status, Pageable pageable,
                                          BranchService.Scope scope) {
        Page<Study> page;
        if (scope != null) {
            page = studyRepository.findByCenterAndBranch(centerId, scope.branchId(), scope.includeUnassigned(), status, pageable);
        } else if (status != null) {
            page = studyRepository.findByCenterIdAndStatus(centerId, status, pageable);
        } else {
            page = studyRepository.findByCenterId(centerId, pageable);
        }
        // Bulk-fetch all billings for this page in one query instead of 1 query per study
        List<Long> studyIds = page.getContent().stream().map(Study::getId).toList();
        Map<Long, Billing> billingMap = studyIds.isEmpty() ? Map.of() :
                billingRepository.findByStudyIdIn(studyIds).stream()
                        .collect(Collectors.toMap(b -> b.getStudy().getId(), Function.identity()));
        return page.map(s -> toResponseWithBilling(s, billingMap.get(s.getId())));
    }

    public StudyResponse getStudy(Long id, UserPrincipal caller) {
        Study study = studyRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Study", "id", id));
        accessGuard.check(study, caller);
        return toResponse(study);
    }

    public StudyResponse getStudyByLabNo(String labNo, UserPrincipal caller) {
        Study study = studyRepository.findByLabNo(labNo)
                .orElseThrow(() -> new ResourceNotFoundException("Study", "labNo", labNo));
        accessGuard.check(study, caller);
        return toResponse(study);
    }

    @Transactional
    public StudyResponse updateStatus(Long id, StudyStatus status, UserPrincipal caller) {
        Study study = studyRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Study", "id", id));
        accessGuard.check(study, caller);
        // Only front-desk / scan steps can be set by hand; reporting steps follow the report itself
        if (status != StudyStatus.READY_FOR_SCAN && status != StudyStatus.SCAN_COMPLETED
                && status != StudyStatus.IMAGE_AVAILABLE && status != StudyStatus.DELIVERED) {
            throw new IllegalArgumentException("This status is set automatically and cannot be changed by hand.");
        }
        if (status == StudyStatus.DELIVERED && study.getStatus() != StudyStatus.APPROVED
                && study.getStatus() != StudyStatus.DELIVERED) {
            throw new IllegalArgumentException("A study can be marked delivered only after its report is final.");
        }
        boolean reportingStarted = study.getStatus() == StudyStatus.ASSIGNED
                || study.getStatus() == StudyStatus.REPORT_PENDING || study.getStatus() == StudyStatus.REPORT_COMPLETED
                || study.getStatus() == StudyStatus.APPROVED || study.getStatus() == StudyStatus.DELIVERED;
        if (reportingStarted && status != StudyStatus.DELIVERED) {
            throw new IllegalArgumentException("Reporting has already started on this study.");
        }
        study.setStatus(status);
        return toResponse(studyRepository.save(study));
    }

    @Transactional
    public StudyResponse linkOrthancStudy(String accessionNumber, String orthancStudyId, String studyInstanceUid,
                                          UserPrincipal caller) {
        Study study = studyRepository.findByAccessionNumber(accessionNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Study", "accessionNumber", accessionNumber));
        // Integration endpoint: the only study call SUPER_ADMIN may make across centers
        if (!Role.SUPER_ADMIN.name().equals(caller.getRole())) {
            accessGuard.check(study, caller);
        }
        study.setOrthancStudyId(orthancStudyId);
        study.setStudyInstanceUid(studyInstanceUid);
        study.setStatus(StudyStatus.IMAGE_AVAILABLE);
        return toResponse(studyRepository.save(study));
    }

    @Transactional
    public StudyResponse syncWithOrthanc(Long studyId, UserPrincipal caller) {
        Study study = studyRepository.findById(studyId)
                .orElseThrow(() -> new ResourceNotFoundException("Study", "id", studyId));
        accessGuard.check(study, caller);

        var result = orthancService.findStudyByAccessionNumber(study.getAccessionNumber());
        if (result.isEmpty()) {
            throw new IllegalStateException(
                "No DICOM study found in Orthanc with accession number: " + study.getAccessionNumber());
        }

        study.setOrthancStudyId(result.get().get("orthancStudyId"));
        study.setStudyInstanceUid(result.get().get("studyInstanceUid"));
        if (study.getStatus() == StudyStatus.READY_FOR_SCAN
                || study.getStatus() == StudyStatus.SCAN_COMPLETED) {
            study.setStatus(StudyStatus.IMAGE_AVAILABLE);
        }
        return toResponse(studyRepository.save(study));
    }

    private String generateLabNo(Long centerId) {
        String date = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        long count = studyRepository.countByCenterId(centerId) + 1;
        // C{centerId} prefix makes lab numbers globally unique across centers.
        // Skip numbers already taken (a deleted study lowers the count).
        String labNo = String.format("C%d-LAB%s%03d", centerId, date, count);
        while (studyRepository.findByLabNo(labNo).isPresent()) {
            labNo = String.format("C%d-LAB%s%03d", centerId, date, ++count);
        }
        return labNo;
    }

    public StudyResponse toResponse(Study s) {
        Optional<Billing> billing = billingRepository.findByStudyId(s.getId());
        return toResponseWithBilling(s, billing.orElse(null));
    }

    private StudyResponse toResponseWithBilling(Study s, Billing billing) {
        return StudyResponse.builder()
                .id(s.getId())
                .labNo(s.getLabNo())
                .patientId(s.getPatient().getId())
                .patientName(s.getPatient().getFullName())
                .patientCode(s.getPatient().getPatientCode())
                .centerId(s.getCenter().getId())
                .centerName(s.getCenter().getName())
                .branchId(s.getBranch() != null ? s.getBranch().getId() : null)
                .branchName(s.getBranch() != null ? s.getBranch().getName() : null)
                .branchAddress(s.getBranch() != null ? s.getBranch().getAddress() : null)
                .branchPhone(s.getBranch() != null ? s.getBranch().getPhone() : null)
                .branchMain(s.getBranch() != null ? s.getBranch().getIsMain() : null)
                .workstationEnabled(s.getCenter().usesWorkstation())
                .studyDescription(s.getStudyDescription())
                .modality(s.getModality())
                .bodyPart(s.getBodyPart())
                .clinicalHistory(s.getClinicalHistory())
                .referringDoctor(s.getReferringDoctor())
                .accessionNumber(s.getAccessionNumber())
                .orthancStudyId(s.getOrthancStudyId())
                .imagesPurgedAt(s.getImagesPurgedAt())
                .studyInstanceUid(s.getStudyInstanceUid())
                .status(s.getStatus())
                .assignedDoctorId(s.getAssignedDoctor() != null ? s.getAssignedDoctor().getId() : null)
                .assignedDoctorName(s.getAssignedDoctor() != null ? s.getAssignedDoctor().getName() : null)
                .assignedAt(s.getAssignedAt())
                .createdAt(s.getCreatedAt())
                .billing(billing != null ? toBillingResponse(billing) : null)
                .build();
    }

    private BillingResponse toBillingResponse(Billing b) {
        return BillingResponse.builder()
                .id(b.getId())
                .studyId(b.getStudy().getId())
                .labNo(b.getStudy().getLabNo())
                .invoiceNo(b.getInvoiceNo())
                .testName(b.getTestName())
                .amount(b.getAmount())
                .discount(b.getDiscount())
                .tax(b.getTax())
                .netAmount(b.getNetAmount())
                .paymentStatus(b.getPaymentStatus())
                .paymentMode(b.getPaymentMode())
                .paymentDate(b.getPaymentDate())
                .createdAt(b.getCreatedAt())
                .build();
    }
}
