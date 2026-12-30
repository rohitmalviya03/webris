package com.webris.ris.entity;

import com.webris.ris.enums.CenterPlan;
import com.webris.ris.enums.PlanRequestStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/** A center admin's request to change or renew the center's plan; reviewed by a super admin. */
@Entity
@Table(name = "plan_upgrade_requests")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PlanUpgradeRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "center_id", nullable = false)
    private Center center;

    @Enumerated(EnumType.STRING)
    @Column(name = "current_plan", nullable = false)
    private CenterPlan currentPlan;

    @Enumerated(EnumType.STRING)
    @Column(name = "requested_plan", nullable = false)
    private CenterPlan requestedPlan;

    @Column(name = "current_workstation")
    private Boolean currentWorkstation;

    @Column(name = "requested_workstation")
    private Boolean requestedWorkstation;

    @Column(name = "current_extra_branches")
    private Integer currentExtraBranches;

    @Column(name = "requested_extra_branches")
    private Integer requestedExtraBranches;

    @Column(name = "current_extra_radiologists")
    private Integer currentExtraRadiologists;

    @Column(name = "requested_extra_radiologists")
    private Integer requestedExtraRadiologists;

    @Enumerated(EnumType.STRING)
    @Column(name = "current_retention")
    private com.webris.ris.enums.StorageRetention currentRetention;

    @Enumerated(EnumType.STRING)
    @Column(name = "requested_retention")
    private com.webris.ris.enums.StorageRetention requestedRetention;

    /** Plan + add-on monthly price × months, recorded when approved. */
    @Column(name = "approved_amount", precision = 12, scale = 2)
    private java.math.BigDecimal approvedAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private PlanRequestStatus status = PlanRequestStatus.PENDING;

    @Column(length = 1000)
    private String note;

    @Column(name = "requested_by_id")
    private Long requestedById;

    @Column(name = "requested_by_name")
    private String requestedByName;

    @Column(name = "reviewed_by_id")
    private Long reviewedById;

    @Column(name = "admin_note", length = 1000)
    private String adminNote;

    @Column(name = "approved_months")
    private Integer approvedMonths;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
