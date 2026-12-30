package com.webris.ris.dto.request;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class DeletionReview {
    @Size(max = 1000)
    private String note;

    /** On approve: also remove DICOM images from the PACS. Default true. */
    private Boolean deleteImages;
}
