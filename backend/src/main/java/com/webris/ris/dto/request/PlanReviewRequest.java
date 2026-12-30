package com.webris.ris.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PlanReviewRequest {
    /** Months the approved plan runs for (default 1). Ignored when rejecting. */
    @Min(1)
    @Max(36)
    private Integer months;

    @Size(max = 1000)
    private String adminNote;
}
