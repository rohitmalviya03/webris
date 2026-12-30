package com.webris.ris.service;

import com.webris.ris.entity.Center;
import com.webris.ris.entity.PlanInvoice;
import com.webris.ris.enums.CenterPlan;
import com.webris.ris.enums.SubscriptionStatus;
import com.webris.ris.repository.CenterRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Prepaid renewals: when a paid plan's period ends, the plan moves on to the next period of the same length and a
 * RENEWAL invoice is emailed with a payment link. It can be paid for a few days (renewal-due-days); if it is still
 * unpaid after that, new work is paused (PaymentLockCache).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RenewalService {

    private final CenterRepository centerRepository;
    private final InvoiceService invoiceService;
    private final PaymentService paymentService;
    private final CustomerEmailService emails;

    @Value("${app.billing.auto-renew:true}") private boolean autoRenew;
    @Value("${app.billing.renewal-due-days:5}") private int renewalDueDays;

    public boolean autoRenew() {
        return autoRenew;
    }

    public int renewalDueDays() {
        return renewalDueDays;
    }

    /** Every day at 00:20 IST, before plans are marked expired at 00:30. */
    @Scheduled(cron = "0 20 0 * * *", zone = "Asia/Kolkata")
    public void renewEndedPlans() {
        if (!autoRenew) return;
        LocalDateTime now = LocalDateTime.now();
        List<Long> due = centerRepository.findAll().stream()
                .filter(c -> Boolean.TRUE.equals(c.getIsActive()))
                .filter(c -> c.getSubscriptionStatus() == SubscriptionStatus.ACTIVE)
                .filter(c -> c.getPlan() != null && c.getPlan() != CenterPlan.TRIAL)
                .filter(c -> c.getPlanEndDate() != null && c.getPlanEndDate().isBefore(now)
                        // only plans that ended in the last 3 days (a server that was down catches up; old ones are left alone)
                        && c.getPlanEndDate().isAfter(now.minusDays(3)))
                .map(Center::getId).toList();
        for (Long id : due) {
            try {
                PlanInvoice inv = renew(id);
                if (inv == null) continue;
                sendRequest(inv);
            } catch (Exception e) {
                log.error("Could not renew the plan of center {}", id, e);
            }
        }
        if (!due.isEmpty()) log.info("Renewal invoices made for {} center(s)", due.size());
    }

    /** Moves the center to its next period and makes the invoice. */
    @Transactional
    public PlanInvoice renew(Long centerId) {
        Center c = centerRepository.findById(centerId).orElse(null);
        if (c == null || c.getPlanEndDate() == null) return null;
        int months = InvoiceService.months(c.getPlanStartDate(), c.getPlanEndDate());
        LocalDateTime start = c.getPlanEndDate().toLocalDate().plusDays(1).atStartOfDay();
        LocalDateTime end = start.toLocalDate().plusMonths(months).minusDays(1).atTime(23, 59, 59);
        c.setPlanStartDate(start);
        c.setPlanEndDate(end);
        centerRepository.save(c);
        LocalDate dueDate = start.toLocalDate().plusDays(Math.max(0, renewalDueDays));
        PlanInvoice inv = invoiceService.createForRenewal(c, months, dueDate);
        log.info("Center {} renewed to {} .. {}, invoice {} due {}", c.getId(), start.toLocalDate(), end.toLocalDate(),
                inv.getInvoiceNo(), dueDate);
        return inv;
    }

    /** Email with a Razorpay link when online payment is set up; otherwise with UPI / bank / cheque details. */
    private void sendRequest(PlanInvoice inv) {
        if (inv.getTotal() == null || inv.getTotal().signum() <= 0) return;
        try {
            paymentService.sendPaymentLink(inv.getId());
        } catch (Exception e) {
            log.warn("Payment link for {} failed ({}); sending the request without it", inv.getInvoiceNo(), e.getMessage());
            centerRepository.findById(inv.getCenterId()).ifPresent(c -> emails.paymentRequest(c, invoiceService.get(inv.getId()), null));
        }
    }
}
