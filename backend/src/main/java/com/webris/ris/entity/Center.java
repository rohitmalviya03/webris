package com.webris.ris.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.webris.ris.enums.SubscriptionStatus;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "centers")
@JsonIgnoreProperties({"hibernateLazyInitializer", "handlerType"})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Center {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    /** Short, unique code added to every username of this center, e.g. "priya@sunrise". */
    @Column(name = "code", length = 20, unique = true)
    private String code;

    private String address;
    private String phone;
    private String email;
    private String website;

    @Column(name = "contact_person")
    private String contactPerson;

    private String city;
    private String state;
    private String pincode;

    @Column(name = "logo_url")
    private String logoUrl;

    @Column(name = "is_active")
    @Builder.Default
    private Boolean isActive = true;

    /** Plan code from subscription_plans (STARTER, PROFESSIONAL ... or a plan the super admin made) */
    @Column(name = "plan", length = 40)
    @Builder.Default
    private String plan = com.webris.ris.config.PlanCatalog.STARTER;

    @Enumerated(EnumType.STRING)
    @Column(name = "subscription_status")
    @Builder.Default
    private SubscriptionStatus subscriptionStatus = SubscriptionStatus.ACTIVE;

    @Column(name = "plan_start_date")
    private LocalDateTime planStartDate;

    @Column(name = "plan_end_date")
    private LocalDateTime planEndDate;

    @Column(name = "max_studies_per_month")
    @Builder.Default
    private Integer maxStudiesPerMonth = 100;

    private String notes;

    @Column(name = "require_report_approval")
    @Builder.Default
    private Boolean requireReportApproval = true;

    /**
     * true  = radiologists report from the workstation (DICOM viewer + report editor).
     * false = report editor only, for centers without PACS integration.
     * null (centers created before this setting) is treated as true.
     */
    @Column(name = "workstation_enabled")
    @Builder.Default
    private Boolean workstationEnabled = true;

    /** Extra centers (branches) bought as add-ons, on top of the centers the plan includes. */
    @Column(name = "extra_branches")
    @Builder.Default
    private Integer extraBranches = 0;

    /** Extra radiologist IDs bought as add-ons, on top of the plan's radiologists. */
    @Column(name = "extra_radiologists")
    @Builder.Default
    private Integer extraRadiologists = 0;

    /** How long DICOM images are kept; 1 month is included, longer is a per-study add-on. */
    @Enumerated(EnumType.STRING)
    @Column(name = "storage_retention")
    @Builder.Default
    private com.webris.ris.enums.StorageRetention storageRetention = com.webris.ris.enums.StorageRetention.MONTH_1;

    public com.webris.ris.enums.StorageRetention retention() {
        return storageRetention != null ? storageRetention : com.webris.ris.enums.StorageRetention.MONTH_1;
    }

    // ── Custom plan terms (used only when plan = CUSTOM) ──
    @Column(name = "custom_plan_price", precision = 12, scale = 2)
    private java.math.BigDecimal customPlanPrice;

    @Column(name = "custom_workstation_price", precision = 12, scale = 2)
    private java.math.BigDecimal customWorkstationPrice;

    @Column(name = "custom_extra_study_price", precision = 12, scale = 2)
    private java.math.BigDecimal customExtraStudyPrice;

    @Column(name = "custom_max_centers")
    private Integer customMaxCenters;

    /** 0 = unlimited */
    @Column(name = "custom_max_radiologists")
    private Integer customMaxRadiologists;

    public boolean onCustomPlan() {
        return com.webris.ris.config.PlanCatalog.CUSTOM.equals(plan);
    }

    /** Centers included in the center's plan (custom terms for CUSTOM). */
    public int planCenters() {
        if (onCustomPlan() && customMaxCenters != null) return Math.max(1, customMaxCenters);
        return com.webris.ris.config.PlanCatalog.of(plan).maxCenters();
    }

    /** Radiologists included in the center's plan; 0 = unlimited. */
    public int planRadiologists() {
        if (onCustomPlan() && customMaxRadiologists != null) return Math.max(0, customMaxRadiologists);
        return com.webris.ris.config.PlanCatalog.of(plan).maxRadiologists();
    }

    public int extraBranchCount() {
        return extraBranches != null ? Math.max(0, extraBranches) : 0;
    }

    public int extraRadiologistCount() {
        return extraRadiologists != null ? Math.max(0, extraRadiologists) : 0;
    }

    /** Effective workstation setting (null counts as enabled). */
    public boolean usesWorkstation() {
        return !Boolean.FALSE.equals(workstationEnabled);
    }

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
