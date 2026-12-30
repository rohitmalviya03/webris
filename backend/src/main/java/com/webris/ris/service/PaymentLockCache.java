package com.webris.ris.service;

import com.webris.ris.entity.PlanInvoice;
import com.webris.ris.repository.PlanInvoiceRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Answers "is this centre's work paused for an unpaid invoice?" on every request, so the answer is kept
 * for a minute per centre and dropped whenever one of its invoices changes.
 *
 * A centre is paused while a purchase invoice (new centre, plan change) is unpaid, or a renewal invoice is unpaid after its due date. A payment the centre
 * has reported (UPI / bank / cheque / cash) keeps it working for a few days while LabNexa checks it.
 */
@Component
public class PaymentLockCache {

    private static final long TTL_MS = 60_000;

    private final PlanInvoiceRepository repository;

    @Value("${app.billing.lock-enabled:true}") private boolean lockEnabled;
    @Value("${app.billing.claim-grace-days:3}") private int claimGraceDays;


    private record Entry(Optional<PlanInvoice> invoice, long at) {}
    private final Map<Long, Entry> cache = new ConcurrentHashMap<>();

    public PaymentLockCache(@Lazy PlanInvoiceRepository repository) {
        this.repository = repository;
    }

    public boolean enabled() {
        return lockEnabled;
    }

    /**
     * Prepaid: a new centre or a plan change is a purchase, so work starts only once it is paid.
     * A renewal invoice can be paid until its due date (a few days into the new period).
     */
    public static boolean isPurchase(PlanInvoice i) {
        return "NEW_CENTER".equals(i.getSource()) || "PLAN_CHANGE".equals(i.getSource());
    }

    public int claimGraceDays() {
        return claimGraceDays;
    }

    /** The oldest overdue invoice that pauses this centre, if any. */
    public Optional<PlanInvoice> blockingInvoice(Long centerId) {
        if (!lockEnabled || centerId == null) return Optional.empty();
        long now = System.currentTimeMillis();
        Entry e = cache.get(centerId);
        if (e != null && now - e.at() < TTL_MS) return e.invoice();
        Optional<PlanInvoice> found = compute(centerId);
        cache.put(centerId, new Entry(found, now));
        return found;
    }

    public void invalidate(Long centerId) {
        if (centerId != null) cache.remove(centerId);
    }

    private Optional<PlanInvoice> compute(Long centerId) {
        LocalDate today = LocalDate.now();
        List<PlanInvoice> unpaid = repository.findByCenterIdAndStatus(centerId, "UNPAID");
        return unpaid.stream()
                .filter(i -> i.getTotal() != null && i.getTotal().signum() > 0)
                .filter(i -> isPurchase(i) || (i.getDueDate() != null && i.getDueDate().isBefore(today)))
                .filter(i -> !claimCovers(i))
                .min(Comparator.comparing(PlanInvoice::getIssueDate).thenComparing(PlanInvoice::getId));
    }

    /** A reported payment still being checked keeps the centre working for a few days. */
    public boolean claimCovers(PlanInvoice i) {
        return "PENDING".equals(i.getClaimStatus()) && i.getClaimAt() != null
                && i.getClaimAt().isAfter(LocalDateTime.now().minusDays(Math.max(0, claimGraceDays)));
    }
}
