package com.webris.ris.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** A plan the super admin offers (Starter, Professional ... or any new one). */
@Entity
@Table(name = "subscription_plans")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SubscriptionPlan {

    /** STARTER, PROFESSIONAL, GOLD_2027 ... stored on centers; never changes once made */
    @Id
    @Column(length = 40)
    private String code;

    @Column(nullable = false, length = 60) private String label;
    @Column(length = 300) private String description;

    /** 0 = no monthly limit */
    @Column(name = "max_studies_per_month", nullable = false) private Integer maxStudiesPerMonth;
    @Column(name = "default_days", nullable = false) private Integer defaultDays;
    /** 0 = unlimited */
    @Column(name = "max_radiologists", nullable = false) private Integer maxRadiologists;
    @Column(name = "max_centers", nullable = false) private Integer maxCenters;

    @Column(name = "monthly_price", precision = 12, scale = 2, nullable = false) private BigDecimal monthlyPrice;
    @Column(name = "extra_study_price", precision = 12, scale = 2, nullable = false) private BigDecimal extraStudyPrice;

    /** One feature per line, shown on the plan card */
    @Column(columnDefinition = "TEXT") private String features;

    /** Offered for new centers and plan changes */
    @Column(nullable = false) @Builder.Default private Boolean active = true;
    @Column(name = "sort_order", nullable = false) @Builder.Default private Integer sortOrder = 100;
    /** TRIAL and CUSTOM: cannot be deleted */
    @Column(name = "system_plan", nullable = false) @Builder.Default private Boolean systemPlan = false;

    @Column(name = "updated_at") private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    protected void touch() {
        updatedAt = LocalDateTime.now();
    }
}
