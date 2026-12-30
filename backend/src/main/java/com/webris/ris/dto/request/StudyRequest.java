package com.webris.ris.dto.request;

import com.webris.ris.enums.Modality;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class StudyRequest {
    @NotNull
    private Long patientId;
    @NotBlank
    private String studyDescription;
    @NotNull
    private Modality modality;
    private String bodyPart;
    private String clinicalHistory;
    private String referringDoctor;

    /** Branch where the study is registered; null = main branch. */
    private Long branchId;

    /** Optional: bill the study in the same request. Leave out to bill later from Billing. */
    @Valid
    private StudyBillingRequest billing;
}
