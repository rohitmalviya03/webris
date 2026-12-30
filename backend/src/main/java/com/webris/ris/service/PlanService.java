package com.webris.ris.service;

import com.webris.ris.config.PlanCatalog;
import com.webris.ris.dto.request.PlanChangeRequest;
import com.webris.ris.dto.request.PlanReviewRequest;
import com.webris.ris.dto.response.PlanInfoResponse;
import com.webris.ris.dto.response.PlanRequestResponse;
import com.webris.ris.entity.Center;
import com.webris.ris.entity.PlanUpgradeRequest;
import com.webris.ris.entity.User;
import com.webris.ris.enums.PlanRequestStatus;
import com.webris.ris.enums.SubscriptionStatus;
import com.webris.ris.exception.PlanRestrictionException;
import com.webris.ris.exception.ResourceNotFoundException;
import com.webris.ris.repository.CenterRepository;
import com.webris.ris.repository.PlanUpgradeRequestRepository;
import com.webris.ris.repository.StudyRepository;
import com.webris.ris.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Subscription plan rules for centers: default dates, monthly study limit,
 * expiry, and the plan change request / approval flow.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PlanService {

    public static final String ACCESS_OK = "OK";
    public static final String ACCESS_EXPIRED = "EXPIRED";
    public static final String ACCESS_BLOCKED = "BLOCKED";

    private final CenterRepository centerRepository;
    private final StudyRepository studyRepository;
    private final UserRepository userRepository;
    private final PlanUpgradeRequestRepository requestRepository;
    private final PricingService pricingService;
    private final InvoiceService invoiceService;
    private final CustomerEmailService customerEmailService;
    private final com.webris.ris.repository.BranchRepository branchRepository;

    // ── Rules ────────────────────────────────────────────────────────────────

    /** Center switched off by a super admin, or suspended: its users cannot sign in. */
    public static boolean isBlocked(Center c) {
        return c != null && (!Boolean.TRUE.equals(c.getIsActive())
                || c.getSubscriptionStatus() == SubscriptionStatus.SUSPENDED);
    }

    /** Plan marked expired, or its end date has passed. Users can sign in but not add new studies. */
    public static boolean isExpired(Center c) {
        if (c == null) return false;
        if (c.getSubscriptionStatus() == SubscriptionStatus.EXPIRED) return true;
        return c.getPlanEndDate() != null && c.getPlanEndDate().isBefore(LocalDateTime.now());
    }

    public static String access(Center c) {
        if (isBlocked(c)) return ACCESS_BLOCKED;
        if (isExpired(c)) return ACCESS_EXPIRED;
        return ACCESS_OK;
    }

    /** Fills a missing start date with now and a missing end date with the plan's default length. */
    public static void applyDefaultDates(Center c) {
        if (c.getPlanStartDate() == null) {
            c.setPlanStartDate(LocalDateTime.now());
        }
        if (c.getPlanEndDate() == null && c.getPlan() != null) {
            c.setPlanEndDate(c.getPlanStartDate()
                    .plusDays(PlanCatalog.of(c.getPlan()).defaultDays())
                    .withHour(23).withMinute(59).withSecond(59).withNano(0));
        }
    }

    private long studiesThisMonth(Long centerId) {
        LocalDateTime monthStart = LocalDateTime.now().withDayOfMonth(1).truncatedTo(ChronoUnit.DAYS);
        return studyRepository.countByCenterIdAndCreatedAtBetween(centerId, monthStart, LocalDateTime.now());
    }

    /** Called before a new study is registered. */
    public void assertCanCreateStudy(Center center) {
        if (isBlocked(center)) {
            throw new PlanRestrictionException(
                    "Your center's account is suspended. Please contact support.");
        }
        if (isExpired(center)) {
            throw new PlanRestrictionException(
                    "Your center's plan has expired, so new studies are paused. " +
                    "Ask your center admin to renew or upgrade the plan.");
        }
        Integer max = center.getMaxStudiesPerMonth();
        if (max != null && max > 0 && studiesThisMonth(center.getId()) >= max
                && pricingService.extraStudyPrice(center).signum() <= 0) {
            // Trial (or a plan without an extra-study price): stop at the limit
            throw new PlanRestrictionException(
                    "Monthly study limit reached (" + max + " studies). " +
                    "Ask your center admin to upgrade the plan.");
        }
        // Paid plans with an extra-study price continue; studies above the limit are charged extra.
    }

    /** Radiologists the center may have: plan's radiologists + purchased extra; 0 = unlimited. */
    public static int allowedRadiologists(Center c) {
        int base = c.planRadiologists();
        return base == 0 ? 0 : base + c.extraRadiologistCount();
    }

    /** Called before a new radiologist user is added to a center. */
    public void assertCanAddRadiologist(Center c) {
        int allowed = allowedRadiologists(c);
        if (allowed == 0) return;
        long active = userRepository.countByCenterIdAndRoleAndIsActiveTrue(c.getId(), com.webris.ris.enums.Role.RADIOLOGIST);
        if (active >= allowed) {
            throw new PlanRestrictionException("Your plan allows " + allowed + " radiologist"
                    + (allowed == 1 ? "" : "s") + ". Add extra radiologists from My Plan.");
        }
    }

    // ── Center side ──────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public PlanInfoResponse getPlanInfo(Long centerId) {
        Center c = centerRepository.findById(centerId)
                .orElseThrow(() -> new ResourceNotFoundException("Center", "id", centerId));
        long used = studiesThisMonth(centerId);
        int max = c.getMaxStudiesPerMonth() != null ? c.getMaxStudiesPerMonth() : 0;

        List<PlanUpgradeRequest> all = requestRepository.findByCenterIdOrderByCreatedAtDesc(centerId);
        PlanRequestResponse pending = all.stream()
                .filter(r -> r.getStatus() == PlanRequestStatus.PENDING)
                .findFirst().map(r -> toResponse(r, c)).orElse(null);

        java.math.BigDecimal planPrice = pricingService.planPrice(c);
        java.math.BigDecimal monthlyNow = pricingService.monthly(c);
        java.math.BigDecimal storageNow = pricingService.storagePricePerStudy(c.retention())
                .multiply(java.math.BigDecimal.valueOf(used));
        long extraStudies = max > 0 ? Math.max(0, used - max) : 0;
        java.math.BigDecimal extraNow = pricingService.extraStudyPrice(c).multiply(java.math.BigDecimal.valueOf(extraStudies));
        PlanCatalog.PlanDefinition def = PlanCatalog.all().stream()
                .filter(p -> p.plan().equals(c.getPlan())).findFirst().orElse(null); // older plans may not be listed

        Long daysLeft = c.getPlanEndDate() == null ? null
                : ChronoUnit.DAYS.between(LocalDateTime.now().toLocalDate(), c.getPlanEndDate().toLocalDate());

        return PlanInfoResponse.builder()
                .centerId(c.getId())
                .centerName(c.getName())
                .plan(c.getPlan())
                .subscriptionStatus(c.getSubscriptionStatus())
                .access(access(c))
                .planStartDate(c.getPlanStartDate())
                .planEndDate(c.getPlanEndDate())
                .daysLeft(daysLeft)
                .maxStudiesPerMonth(max)
                .workstationEnabled(c.usesWorkstation())
                .workstationAddonPrice(java.math.BigDecimal.ZERO)
                .workstationInstallationPrice(pricingService.installationPrice())
                .currentMonthlyPrice(pricingService.monthly(c))
                .maxRadiologists(allowedRadiologists(c))
                .planRadiologists(c.planRadiologists())
                .extraRadiologists(c.extraRadiologistCount())
                .radiologistsUsed(userRepository.countByCenterIdAndRoleAndIsActiveTrue(c.getId(), com.webris.ris.enums.Role.RADIOLOGIST))
                .extraBranches(c.extraBranchCount())
                .branchesAllowed(BranchService.allowedBranches(c))
                .planBranches(c.planCenters())
                .branchesUsed(branchRepository.countByCenterIdAndIsActiveTrue(c.getId()))
                .extraCenterPrice(pricingService.extraCenterPrice())
                .extraRadiologistPrice(pricingService.extraRadiologistPrice())
                .storageRetention(c.retention())
                .storageRetentionLabel(c.retention().label())
                .storagePricePerStudy(pricingService.storagePricePerStudy(c.retention()))
                .storageChargesThisMonth(pricingService.storagePricePerStudy(c.retention())
                        .multiply(java.math.BigDecimal.valueOf(used)))
                .retentionOptions(java.util.Arrays.stream(com.webris.ris.enums.StorageRetention.values())
                        .filter(r -> r.offered() || r == c.retention())
                        .map(r -> PlanInfoResponse.RetentionOption.builder()
                                .retention(r).label(r.label())
                                .pricePerStudy(pricingService.storagePricePerStudy(r)).build())
                        .toList())
                .studiesThisMonth(used)
                .limitReached(max > 0 && used >= max)
                .extraStudyPrice(pricingService.extraStudyPrice(c))
                .extraStudiesThisMonth(max > 0 ? Math.max(0, used - max) : 0)
                .extraChargesThisMonth(pricingService.extraStudyPrice(c)
                        .multiply(java.math.BigDecimal.valueOf(max > 0 ? Math.max(0, used - max) : 0)))
                .planLabel(def != null ? def.label() : c.getPlan())
                .planDescription(def != null ? def.description() : null)
                .planMonthlyPrice(planPrice)
                .extraRadiologistsMonthly(monthlyNow.subtract(planPrice).max(java.math.BigDecimal.ZERO))
                .estimatedThisMonth(monthlyNow.add(storageNow).add(extraNow))
                .oneTimeWorkstation(c.usesWorkstation() ? pricingService.installationPrice() : java.math.BigDecimal.ZERO)
                .oneTimeExtraCenters(pricingService.extraCenterPrice().multiply(java.math.BigDecimal.valueOf(c.extraBranchCount())))
                .pendingRequest(pending)
                .history(all.stream().limit(10).map(r -> toResponse(r, c)).toList())
                .plans(PlanCatalog.offered().stream()
                        .map(p -> PlanInfoResponse.PlanOption.builder()
                                .plan(p.plan())
                                .label(p.label())
                                .description(p.description())
                                .maxStudiesPerMonth(p.maxStudiesPerMonth())
                                .monthlyPrice(pricingService.planPrice(p.plan()))
                                .workstationMonthlyPrice(pricingService.addonPrice(p.plan()))
                                .extraStudyPrice(pricingService.extraStudyPrice(p.plan()))
                                .maxRadiologists(p.maxRadiologists())
                                .maxCenters(p.maxCenters())
                                .features(p.features())
                                .build())
                        .toList())
                .build();
    }

    @Transactional
    public PlanRequestResponse createRequest(Long centerId, Long userId, PlanChangeRequest req) {
        Center c = centerRepository.findById(centerId)
                .orElseThrow(() -> new ResourceNotFoundException("Center", "id", centerId));
        if (req.getRequestedPlan() == null || PlanCatalog.TRIAL.equals(req.getRequestedPlan())) {
            throw new IllegalArgumentException("Please choose a paid plan.");
        }
        if (!PlanCatalog.exists(req.getRequestedPlan()) || !PlanCatalog.of(req.getRequestedPlan()).active()) {
            throw new IllegalArgumentException("This plan is not offered now. Please choose another plan.");
        }
        if (PlanCatalog.CUSTOM.equals(req.getRequestedPlan()) && c.onCustomPlan()) {
            throw new IllegalArgumentException("Your center is already on a custom plan.");
        }
        boolean wantWorkstation = req.getRequestedWorkstation() != null
                ? req.getRequestedWorkstation() : c.usesWorkstation();
        int wantCenters = req.getRequestedExtraBranches() != null
                ? Math.max(0, req.getRequestedExtraBranches()) : c.extraBranchCount();
        int wantRads = req.getRequestedExtraRadiologists() != null
                ? Math.max(0, req.getRequestedExtraRadiologists()) : c.extraRadiologistCount();
        com.webris.ris.enums.StorageRetention wantRetention = req.getRequestedRetention() != null ? req.getRequestedRetention() : c.retention();
        if (req.getRequestedPlan().equals(c.getPlan()) && wantWorkstation == c.usesWorkstation()
                && wantCenters == c.extraBranchCount() && wantRads == c.extraRadiologistCount()
                && wantRetention == c.retention() && !isExpired(c)) {
            throw new IllegalArgumentException("Your center is already on this plan.");
        }
        if (requestRepository.findFirstByCenterIdAndStatus(centerId, PlanRequestStatus.PENDING).isPresent()) {
            throw new IllegalArgumentException(
                    "You already have a pending request. Cancel it first to request a different plan.");
        }
        User user = userRepository.findById(userId).orElse(null);
        PlanUpgradeRequest r = requestRepository.save(PlanUpgradeRequest.builder()
                .center(c)
                .currentPlan(c.getPlan())
                .requestedPlan(req.getRequestedPlan())
                .currentWorkstation(c.usesWorkstation())
                .requestedWorkstation(wantWorkstation)
                .currentExtraBranches(c.extraBranchCount())
                .requestedExtraBranches(wantCenters)
                .currentExtraRadiologists(c.extraRadiologistCount())
                .requestedExtraRadiologists(wantRads)
                .currentRetention(c.retention())
                .requestedRetention(wantRetention)
                .note(req.getNote() != null ? req.getNote().trim() : null)
                .requestedById(userId)
                .requestedByName(user != null ? user.getFullName() : null)
                .build());
        log.info("Plan request {} created: center {} {} -> {}", r.getId(), centerId, c.getPlan(), r.getRequestedPlan());
        return toResponse(r, c);
    }

    @Transactional
    public void cancelRequest(Long centerId, Long requestId) {
        PlanUpgradeRequest r = requestRepository.findById(requestId)
                .filter(x -> x.getCenter().getId().equals(centerId))
                .orElseThrow(() -> new ResourceNotFoundException("Plan request", "id", requestId));
        if (r.getStatus() != PlanRequestStatus.PENDING) {
            throw new IllegalArgumentException("Only pending requests can be cancelled.");
        }
        r.setStatus(PlanRequestStatus.CANCELLED);
        r.setReviewedAt(LocalDateTime.now());
    }

    // ── Super admin side ─────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<PlanRequestResponse> listRequests(PlanRequestStatus status) {
        return requestRepository.findAllWithCenter(status).stream()
                .map(r -> toResponse(r, r.getCenter())).toList();
    }

    @Transactional(readOnly = true)
    public long pendingCount() {
        return requestRepository.countByStatus(PlanRequestStatus.PENDING);
    }

    @Transactional
    public PlanRequestResponse approve(Long requestId, Long reviewerId, PlanReviewRequest req) {
        PlanUpgradeRequest r = pendingRequest(requestId);
        int months = req != null && req.getMonths() != null ? req.getMonths() : 1;
        Center c = r.getCenter();

        if (PlanCatalog.CUSTOM.equals(r.getRequestedPlan())) {
            // Terms are agreed with the customer and set in the center form; just close the request.
            r.setStatus(PlanRequestStatus.APPROVED);
            r.setReviewedById(reviewerId);
            r.setReviewedAt(LocalDateTime.now());
            r.setAdminNote(req != null ? req.getAdminNote() : null);
            return toResponse(r, c);
        }

        LocalDateTime now = LocalDateTime.now();
        c.setPlan(r.getRequestedPlan());
        c.setSubscriptionStatus(SubscriptionStatus.ACTIVE);
        c.setMaxStudiesPerMonth(PlanCatalog.of(r.getRequestedPlan()).maxStudiesPerMonth());
        c.setPlanStartDate(now);
        c.setPlanEndDate(now.plusMonths(months).withHour(23).withMinute(59).withSecond(59).withNano(0));
        boolean workstation = r.getRequestedWorkstation() != null ? r.getRequestedWorkstation() : c.usesWorkstation();
        c.setWorkstationEnabled(workstation);
        int centers = r.getRequestedExtraBranches() != null ? r.getRequestedExtraBranches() : c.extraBranchCount();
        int rads = r.getRequestedExtraRadiologists() != null ? r.getRequestedExtraRadiologists() : c.extraRadiologistCount();
        c.setExtraBranches(centers);
        c.setExtraRadiologists(rads);
        if (r.getRequestedRetention() != null) c.setStorageRetention(r.getRequestedRetention());
        centerRepository.save(c);
        java.math.BigDecimal amount = pricingService.monthly(r.getRequestedPlan(), workstation, centers, rads)
                .multiply(java.math.BigDecimal.valueOf(months));
        amount = amount.add(oneTimeCharge(r)); // workstation installation and new extra centers
        r.setApprovedAmount(amount);

        r.setStatus(PlanRequestStatus.APPROVED);
        r.setApprovedMonths(months);
        r.setReviewedById(reviewerId);
        r.setReviewedAt(now);
        r.setAdminNote(req != null ? req.getAdminNote() : null);
        com.webris.ris.entity.PlanInvoice invoice = invoiceService.createForPlanChange(r, c, months);
        customerEmailService.planApproved(c, invoice, r.getAdminNote());
        log.info("Plan request {} approved: center {} now {} for {} month(s)", r.getId(), c.getId(), c.getPlan(), months);
        return toResponse(r, c);
    }

    @Transactional
    public PlanRequestResponse reject(Long requestId, Long reviewerId, PlanReviewRequest req) {
        PlanUpgradeRequest r = pendingRequest(requestId);
        r.setStatus(PlanRequestStatus.REJECTED);
        r.setReviewedById(reviewerId);
        r.setReviewedAt(LocalDateTime.now());
        r.setAdminNote(req != null ? req.getAdminNote() : null);
        customerEmailService.planRejected(r.getCenter(), PlanCatalog.of(r.getRequestedPlan()).label(), r.getAdminNote());
        return toResponse(r, r.getCenter());
    }

    private PlanUpgradeRequest pendingRequest(Long requestId) {
        PlanUpgradeRequest r = requestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Plan request", "id", requestId));
        if (r.getStatus() != PlanRequestStatus.PENDING) {
            throw new IllegalArgumentException("This request has already been " + r.getStatus().name().toLowerCase() + ".");
        }
        return r;
    }

    // ── Daily job ────────────────────────────────────────────────────────────

    /** Every day at 00:30 IST, mark centers whose plan end date has passed as EXPIRED. */
    @Scheduled(cron = "0 30 0 * * *", zone = "Asia/Kolkata")
    @Transactional
    public void expireOverduePlans() {
        LocalDateTime now = LocalDateTime.now();
        List<Center> overdue = centerRepository.findAll().stream()
                .filter(c -> c.getPlanEndDate() != null && c.getPlanEndDate().isBefore(now))
                .filter(c -> c.getSubscriptionStatus() == SubscriptionStatus.ACTIVE
                        || c.getSubscriptionStatus() == SubscriptionStatus.TRIAL)
                .toList();
        overdue.forEach(c -> c.setSubscriptionStatus(SubscriptionStatus.EXPIRED));
        centerRepository.saveAll(overdue);
        overdue.forEach(customerEmailService::planExpired);
        if (!overdue.isEmpty()) {
            log.info("Marked {} center plan(s) as EXPIRED", overdue.size());
        }
    }

    /** Every day at 09:15 IST, remind centers whose plan ends in 7 days or tomorrow. */
    @Scheduled(cron = "0 15 9 * * *", zone = "Asia/Kolkata")
    @Transactional(readOnly = true)
    public void sendRenewalReminders() {
        java.time.LocalDate today = java.time.LocalDate.now();
        for (Center c : centerRepository.findAll()) {
            if (c.getPlanEndDate() == null || !Boolean.TRUE.equals(c.getIsActive())) continue;
            if (c.getSubscriptionStatus() != SubscriptionStatus.ACTIVE && c.getSubscriptionStatus() != SubscriptionStatus.TRIAL) continue;
            long days = ChronoUnit.DAYS.between(today, c.getPlanEndDate().toLocalDate());
            if (days == 7 || days == 1) customerEmailService.renewalReminder(c, days);
        }
    }

    private PlanRequestResponse toResponse(PlanUpgradeRequest r, Center c) {
        return PlanRequestResponse.builder()
                .id(r.getId())
                .centerId(c.getId())
                .centerName(c.getName())
                .currentPlan(r.getCurrentPlan())
                .requestedPlan(r.getRequestedPlan())
                .currentPlanLabel(PlanCatalog.label(r.getCurrentPlan()))
                .requestedPlanLabel(PlanCatalog.label(r.getRequestedPlan()))
                .currentWorkstation(r.getCurrentWorkstation())
                .requestedWorkstation(r.getRequestedWorkstation())
                .currentExtraBranches(r.getCurrentExtraBranches())
                .requestedExtraBranches(r.getRequestedExtraBranches())
                .currentExtraRadiologists(r.getCurrentExtraRadiologists())
                .requestedExtraRadiologists(r.getRequestedExtraRadiologists())
                .currentRetention(r.getCurrentRetention())
                .requestedRetention(r.getRequestedRetention())
                .requestedStoragePricePerStudy(pricingService.storagePricePerStudy(r.getRequestedRetention()))
                .oneTimeCharge(oneTimeCharge(r))
                .requestedMonthlyPrice(PlanCatalog.CUSTOM.equals(r.getRequestedPlan()) ? null : pricingService.monthly(r.getRequestedPlan(),
                        r.getRequestedWorkstation() == null || r.getRequestedWorkstation(),
                        r.getRequestedExtraBranches() != null ? r.getRequestedExtraBranches() : 0,
                        r.getRequestedExtraRadiologists() != null ? r.getRequestedExtraRadiologists() : 0))
                .approvedAmount(r.getApprovedAmount())
                .status(r.getStatus())
                .note(r.getNote())
                .requestedByName(r.getRequestedByName())
                .adminNote(r.getAdminNote())
                .approvedMonths(r.getApprovedMonths())
                .createdAt(r.getCreatedAt())
                .reviewedAt(r.getReviewedAt())
                .build();
    }

    /** One-time charges a request adds: workstation installation (if switched on) and each newly added extra center. */
    private java.math.BigDecimal oneTimeCharge(PlanUpgradeRequest r) {
        java.math.BigDecimal total = java.math.BigDecimal.ZERO;
        if (Boolean.TRUE.equals(r.getRequestedWorkstation()) && Boolean.FALSE.equals(r.getCurrentWorkstation())) {
            total = total.add(pricingService.installationPrice());
        }
        int added = (r.getRequestedExtraBranches() != null ? r.getRequestedExtraBranches() : 0)
                - (r.getCurrentExtraBranches() != null ? r.getCurrentExtraBranches() : 0);
        if (added > 0) {
            total = total.add(pricingService.extraCenterPrice().multiply(java.math.BigDecimal.valueOf(added)));
        }
        return total;
    }
}
