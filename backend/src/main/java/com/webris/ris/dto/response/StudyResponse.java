package com.webris.ris.dto.response;

import com.webris.ris.enums.Modality;
import com.webris.ris.enums.StudyStatus;
import lombok.*;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StudyResponse {
    private Long id;
    private String labNo;
    private Long patientId;
    private String patientName;
    private String patientCode;
    private Long centerId;
    private String centerName;
    private Long branchId;
    private String branchName;
    private String branchAddress;
    private String branchPhone;
    private Boolean branchMain;
    /** Center setting: false means report editor only (no DICOM viewer). */
    private Boolean workstationEnabled;
    private String studyDescription;
    private Modality modality;
    private String bodyPart;
    private String clinicalHistory;
    private String referringDoctor;
    private String accessionNumber;
    private String orthancStudyId;
    /** Images were removed from PACS after the storage retention ended */
    private LocalDateTime imagesPurgedAt;
    private String studyInstanceUid;
    private StudyStatus status;
    private Long assignedDoctorId;
    private String assignedDoctorName;
    private LocalDateTime assignedAt;
    private LocalDateTime createdAt;
    private BillingResponse billing;
}
