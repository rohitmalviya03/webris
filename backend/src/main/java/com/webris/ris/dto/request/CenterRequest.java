package com.webris.ris.dto.request;

import com.webris.ris.enums.CenterPlan;
import com.webris.ris.enums.SubscriptionStatus;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import java.time.LocalDateTime;

@Data
public class CenterRequest {
    @NotBlank(message = "Enter the centre name")
    private String name;

    private String address;
    private String phone;
    @jakarta.validation.constraints.Email(message = "Enter a valid centre email")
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

    // Center admin credentials — both email and mobile are required and must be globally unique
    @NotBlank(message = "Enter the admin's email")
    @jakarta.validation.constraints.Email(message = "Enter a valid admin email")
    private String adminEmail;
    @NotBlank(message = "Enter the admin's mobile number")
    @jakarta.validation.constraints.Pattern(regexp = "^[+0-9 -]{10,15}$", message = "Enter a valid 10-digit mobile number")
    private String adminMobile;
    private String adminFullName;
    private String adminPassword;
    /** Email the welcome note, plan details and first invoice to the client (default yes) */
    private Boolean sendWelcomeEmail;
    /** Put the temporary password in that email (default yes) */
    private Boolean emailPassword;
}
