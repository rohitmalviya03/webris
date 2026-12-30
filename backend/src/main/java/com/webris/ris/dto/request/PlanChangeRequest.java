package com.webris.ris.dto.request;

import com.webris.ris.enums.CenterPlan;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PlanChangeRequest {
    @NotNull
    private CenterPlan requestedPlan;

    @Size(max = 1000)
    private String note;
}
