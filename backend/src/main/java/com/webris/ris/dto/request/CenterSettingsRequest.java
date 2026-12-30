package com.webris.ris.dto.request;

import lombok.Data;

@Data
public class CenterSettingsRequest {
    private Boolean requireReportApproval;
    /** true = workstation with DICOM viewer, false = report editor only */
    private Boolean workstationEnabled;
}
