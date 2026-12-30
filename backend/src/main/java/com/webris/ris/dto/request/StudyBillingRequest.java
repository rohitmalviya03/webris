package com.webris.ris.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/** Billing details sent together with a new study, so both are saved in one step. */
@Data
public class StudyBillingRequest {
    @NotNull
    @DecimalMin("0.00")
    private BigDecimal amount;

    @DecimalMin("0.00")
    private BigDecimal discount;

    @DecimalMin("0.00")
    private BigDecimal tax;

    @Size(max = 50)
    private String paymentMode;

    @Size(max = 500)
    private String notes;
}
