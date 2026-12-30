package com.webris.ris.dto.response;

import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthResponse {
    private String token;
    @Builder.Default
    private String tokenType = "Bearer";
    private Long userId;
    private String username;
    private String fullName;
    private String role;
    private Long centerId;
    private String centerName;
    /** Suffix added to usernames of this center */
    private String centerCode;
    private Boolean requireReportApproval;
    private Boolean workstationEnabled;
    private Long branchId;
    private String branchName;
}
