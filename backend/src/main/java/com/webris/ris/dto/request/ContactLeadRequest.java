package com.webris.ris.dto.request;

import jakarta.validation.constraints.*;
import lombok.Data;

import java.util.List;

@Data
public class ContactLeadRequest {
    @NotBlank(message = "Please enter your name") @Size(max = 120)
    private String name;

    @NotBlank(message = "Please enter your centre's name") @Size(max = 200)
    private String centerName;

    @Size(max = 120)
    private String city;

    @NotBlank(message = "Please enter a phone number")
    @Pattern(regexp = "^[+0-9 ()-]{8,20}$", message = "Please enter a valid phone number")
    private String phone;

    @Email(message = "Please enter a valid email") @Size(max = 160)
    private String email;

    @NotBlank(message = "Please choose your cases per month") @Size(max = 40)
    private String casesPerMonth;

    @Size(max = 20)
    private String branches;

    @Size(max = 10)
    private List<@Size(max = 30) String> modalities;

    @Size(max = 20)
    private String needsViewer;

    @Size(max = 2000)
    private String message;

    @Pattern(regexp = "^(RIS|LIMS|BOTH)?$", message = "Unknown product")
    private String product;

    @Size(max = 60)
    private String source;

    /** Hidden field; real visitors leave it empty. */
    private String website;
}
