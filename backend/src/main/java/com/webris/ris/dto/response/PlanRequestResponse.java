package com.webris.ris.dto.response;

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
    private String currentPlan;
    private String requestedPlan;
    private String currentPlanLabel;
    private String requestedPlanLabel;
    private Boolean currentWorkstation;
    private Boolean requestedWorkstation;
    private Integer currentExtraBranches;
    private Integer requestedExtraBranches;
    private Integer currentExtraRadiologists;
    private Integer requestedExtraRadiologists;
    private com.webris.ris.enums.StorageRetention currentRetention;
    private com.webris.ris.enums.StorageRetention requestedRetention;
    private java.math.BigDecimal requestedStoragePricePerStudy;
    /** Monthly price of the requested plan + add-on */
    private java.math.BigDecimal requestedMonthlyPrice;
    private java.math.BigDecimal approvedAmount;
    /** One-time workstation installation charge, when the request switches the workstation on */
    private java.math.BigDecimal oneTimeCharge;
    private PlanRequestStatus status;
    private String note;
    private String requestedByName;
    private String adminNote;
    private Integer approvedMonths;
    private LocalDateTime createdAt;
    private LocalDateTime reviewedAt;
}
