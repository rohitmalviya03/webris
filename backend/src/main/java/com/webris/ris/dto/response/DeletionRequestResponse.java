package com.webris.ris.dto.response;

import com.webris.ris.enums.DeletionRequestStatus;
import com.webris.ris.enums.DeletionTarget;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeletionRequestResponse {
    private Long id;
    private DeletionTarget targetType;
    private Long targetId;
    private String targetLabel;
    private String reason;
    private DeletionRequestStatus status;
    private String requestedByName;
    private String reviewNote;
    private String reviewedByName;
    private String branchName;
    /** BRANCH_MANAGER or CENTER_ADMIN: who decides this request right now. */
    private String decidedBy;
    private LocalDateTime createdAt;
    private LocalDateTime reviewedAt;
}
