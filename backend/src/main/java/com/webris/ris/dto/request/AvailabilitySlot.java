package com.webris.ris.dto.request;

import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A weekly slot as sent and shown by the UI: day 1 (Mon) … 7 (Sun), times as "HH:mm". */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AvailabilitySlot {
    @NotNull @Min(1) @Max(7)
    private Integer dayOfWeek;

    @NotBlank @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "Use HH:mm, e.g. 09:00")
    private String startTime;

    @NotBlank @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "Use HH:mm, e.g. 18:00")
    private String endTime;
}
