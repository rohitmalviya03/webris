package com.webris.ris.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** Body for a direct delete by the center admin. */
@Data
public class DeletionActionRequest {
    @NotBlank
    @Size(max = 1000)
    private String reason;

    /** Also remove the study's DICOM images from the PACS (Orthanc). Default true. */
    private Boolean deleteImages;
}
