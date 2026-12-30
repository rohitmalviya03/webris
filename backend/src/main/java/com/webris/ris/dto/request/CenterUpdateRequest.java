package com.webris.ris.dto.request;

import com.webris.ris.enums.CenterPlan;
import com.webris.ris.enums.SubscriptionStatus;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import java.time.LocalDateTime;

@Data
public class CenterUpdateRequest {

    @NotBlank
    private String name;

    private String address;
    private String phone;
    private String email;
    private String website;
    private String contactPerson;
    private String city;
    private String state;
    private String pincode;
    private String notes;

    private CenterPlan plan;
    private SubscriptionStatus subscriptionStatus;
    private LocalDateTime planStartDate;
    private LocalDateTime planEndDate;
    private Integer maxStudiesPerMonth;
    /** Workstation add-on (DICOM viewer). Default true on create. */
    private Boolean workstationEnabled;
    /** Extra centers (branches) beyond the plan's included centers */
    private Integer extraBranches;
    /** Extra radiologist IDs beyond the plan */
    private Integer extraRadiologists;
    /** Custom plan terms (used when plan = CUSTOM) */
    private java.math.BigDecimal customPlanPrice;
    private java.math.BigDecimal customWorkstationPrice;
    private java.math.BigDecimal customExtraStudyPrice;
    private Integer customMaxCenters;
    /** 0 = unlimited */
    private Integer customMaxRadiologists;
    /** Image storage retention; default 1 month (included) */
    private com.webris.ris.enums.StorageRetention storageRetention;
}
