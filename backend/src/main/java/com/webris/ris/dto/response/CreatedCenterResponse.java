package com.webris.ris.dto.response;

import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreatedCenterResponse {
    private CenterResponse center;
    private String adminEmail;
    private String adminMobile;
    private String adminPassword;   // plain-text, shown once
    private String adminFullName;
    private boolean adminCreated;
    private String adminUsername;
    /** First invoice created for the center */
    private String invoiceNo;
    /** WELCOME email queued, SKIPPED (not asked) or NOT_SET_UP (no SMTP) */
    private String welcomeEmail;
}
