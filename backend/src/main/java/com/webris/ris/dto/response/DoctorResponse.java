package com.webris.ris.dto.response;

import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DoctorResponse {
    private Long id;
    private Long userId;
    private String name;
    private String specialization;
    private String qualification;
    private String email;
    private String phone;
    private Boolean isActive;
    private int pendingCases;
    /** Reporting hours (India time) */
    private boolean hasSchedule;
    private boolean availableNow;
    private String todayHours;
    private String nextAvailable;
    private java.util.List<com.webris.ris.dto.request.AvailabilitySlot> weekly;
}
