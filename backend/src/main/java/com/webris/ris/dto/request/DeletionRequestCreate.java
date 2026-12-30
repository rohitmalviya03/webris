package com.webris.ris.dto.request;

import com.webris.ris.enums.DeletionTarget;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class DeletionRequestCreate {
    @NotNull
    private DeletionTarget targetType;

    @NotNull
    private Long targetId;

    @NotBlank
    @Size(max = 1000)
    private String reason;
}
