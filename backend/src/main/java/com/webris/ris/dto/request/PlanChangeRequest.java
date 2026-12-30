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

    @Size(max = 1000)
    private String note;
}
