package com.webris.ris.dto.response;

import com.webris.ris.enums.SubscriptionStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PlanInfoResponse {
    private Long centerId;
    private String centerName;
    private String plan;
    private SubscriptionStatus subscriptionStatus;
    /** OK, EXPIRED or BLOCKED (center inactive or suspended). */
    private String access;
    private LocalDateTime planStartDate;
    private LocalDateTime planEndDate;
    /** Days until planEndDate (negative once past); null when there is no end date. */
    private Long daysLeft;
    private int maxStudiesPerMonth;
    private boolean workstationEnabled;
    private java.math.BigDecimal workstationAddonPrice;
    /** Current plan + add-on, per month */
    private java.math.BigDecimal currentMonthlyPrice;
    /** One-time charge to set up the workstation */
    private java.math.BigDecimal workstationInstallationPrice;
    /** Radiologists allowed now (plan + extra); 0 = unlimited */
    private int maxRadiologists;
    private int planRadiologists;
    private int extraRadiologists;
    private long radiologistsUsed;
    private int extraBranches;
    private int branchesAllowed;
    /** Centers included in the current plan */
    private int planBranches;
    private long branchesUsed;
    private java.math.BigDecimal extraCenterPrice;
    private java.math.BigDecimal extraRadiologistPrice;
    private com.webris.ris.enums.StorageRetention storageRetention;
    private String storageRetentionLabel;
    /** Charged for each study this month for the chosen retention */
    private java.math.BigDecimal storagePricePerStudy;
    private java.math.BigDecimal storageChargesThisMonth;
    private List<RetentionOption> retentionOptions;
    private long studiesThisMonth;
    private boolean limitReached;
    /** Charge per study above the limit; 0 means new studies stop at the limit. */
    private java.math.BigDecimal extraStudyPrice;
    private long extraStudiesThisMonth;
    private java.math.BigDecimal extraChargesThisMonth;
    // ── Plain breakdown for the My Plan page ──
    private String planLabel;
    private String planDescription;
    /** The plan's own monthly price (custom price on a Custom plan) */
    private java.math.BigDecimal planMonthlyPrice;
    /** Monthly cost of extra radiologists (extraRadiologists × price) */
    private java.math.BigDecimal extraRadiologistsMonthly;
    /** Plan + extra radiologists + storage + extra studies, for the current month so far */
    private java.math.BigDecimal estimatedThisMonth;
    /** One-time charges that belong to the current set-up */
    private java.math.BigDecimal oneTimeWorkstation;
    private java.math.BigDecimal oneTimeExtraCenters;
    private PlanRequestResponse pendingRequest;
    private List<PlanRequestResponse> history;
    private List<PlanOption> plans;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RetentionOption {
        private com.webris.ris.enums.StorageRetention retention;
        private String label;
        private java.math.BigDecimal pricePerStudy;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PlanOption {
        private String plan;
        private String label;
        private String description;
        private int maxStudiesPerMonth;
        private java.math.BigDecimal monthlyPrice;
        /** Workstation add-on price for this plan */
        private java.math.BigDecimal workstationMonthlyPrice;
        private java.math.BigDecimal extraStudyPrice;
        /** 0 = unlimited */
        private int maxRadiologists;
        private int maxCenters;
        /** One feature per line */
        private String features;
    }
}
