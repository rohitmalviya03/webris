package com.webris.ris.entity;

import com.webris.ris.enums.DeletionRequestStatus;
import com.webris.ris.enums.DeletionTarget;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/** A center user's request to delete a patient, study or report; decided by the branch manager of its branch, or the center admin. */
@Entity
@Table(name = "deletion_requests")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DeletionRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "center_id", nullable = false)
    private Long centerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false)
    private DeletionTarget targetType;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    /** Human-readable description captured when the request was made (the record may be gone later). */
    @Column(name = "target_label", length = 500)
    private String targetLabel;

    @Column(nullable = false, length = 1000)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private DeletionRequestStatus status = DeletionRequestStatus.PENDING;

    @Column(name = "requested_by_id")
    private Long requestedById;

    @Column(name = "requested_by_name")
    private String requestedByName;

    /** Branch of the record; the branch manager of this branch decides. Null = center admin decides. */
    @Column(name = "branch_id")
    private Long branchId;

    @Column(name = "branch_name")
    private String branchName;

    @Column(name = "reviewed_by_name")
    private String reviewedByName;

    @Column(name = "reviewed_by_id")
    private Long reviewedById;

    @Column(name = "review_note", length = 1000)
    private String reviewNote;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
