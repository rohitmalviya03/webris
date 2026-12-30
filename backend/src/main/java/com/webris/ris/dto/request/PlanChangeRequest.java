package com.webris.ris.dto.request;

import com.webris.ris.enums.CenterPlan;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PlanChangeRequest {
    @NotNull
    private CenterPlan requestedPlan;

    /** Workstation add-on wanted with the plan. Null keeps the current setting. */
    private Boolean requestedWorkstation;

    /** Extra centers (branches) wanted. Null keeps the current number. */
    @jakarta.validation.constraints.Min(0)
    @jakarta.validation.constraints.Max(100)
    private Integer requestedExtraBranches;

    /** Extra radiologist IDs wanted. Null keeps the current number. */
    @jakarta.validation.constraints.Min(0)
    @jakarta.validation.constraints.Max(500)
    private Integer requestedExtraRadiologists;

    /** Storage retention wanted. Null keeps the current one. */
    private com.webris.ris.enums.StorageRetention requestedRetention;

    @Size(max = 1000)
    private String note;
}
