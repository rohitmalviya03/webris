package com.webris.ris.dto.response;

import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** How reports and bills of a branch are headed. Sent to the UI, and accepted back when saving. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReportHeaderDto {
    private Long branchId;
    private String branchName;
    private boolean mainBranch;
    /** The center's name, used when title is empty */
    private String centerName;

    @Size(max = 150) private String title;
    @Size(max = 200) private String tagline;
    @Size(max = 255) private String address;
    @Size(max = 40)  private String phone;
    @Size(max = 150) private String email;
    @Size(max = 150) private String website;
    @Size(max = 250) private String registration;
    @Size(max = 600) private String footer;

    @Pattern(regexp = "^(SYSTEM|PREPRINTED)?$")
    private String letterheadMode;
    @Min(10) @Max(120) private Integer headerSpaceMm;
    @Min(0)  @Max(80)  private Integer footerSpaceMm;

    /** Public URL of the logo, or null */
    private String logoUrl;
}
