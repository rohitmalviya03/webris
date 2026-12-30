package com.webris.ris.dto.response;

import com.webris.ris.enums.CenterPlan;
import com.webris.ris.enums.PlanRequestStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PlanRequestResponse {
    private Long id;
    private Long centerId;
    private String centerName;
    private CenterPlan currentPlan;
    private CenterPlan requestedPlan;
    private PlanRequestStatus status;
    private String note;
    private String requestedByName;
    private String adminNote;
    private Integer approvedMonths;
    private LocalDateTime createdAt;
    private LocalDateTime reviewedAt;
}
