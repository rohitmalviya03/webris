package com.webris.ris.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/** Numbers for the radiologist's own dashboard. All counts are for this radiologist only. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DoctorStatsResponse {
    /** Cases waiting for this radiologist (assigned + draft started) */
    private long pending;
    /** Of the pending, how many already have a saved draft */
    private long drafts;
    /** Cases assigned to this radiologist today */
    private long assignedToday;
    /** Final reports */
    private long reportedToday;
    private long reportedThisWeek;
    private long reportedThisMonth;
    private long reportedAllTime;
    /** Average hours from assignment to final report, this month; null when nothing reported yet */
    private Double avgTurnaroundHoursThisMonth;
    /** When the oldest pending case was assigned; null when nothing is pending */
    private LocalDateTime oldestPendingAssignedAt;
    /** Reporting hours right now */
    private boolean hasSchedule;
    private boolean availableNow;
    private String todayHours;
    private String nextAvailable;
    /** Latest final reports */
    private List<RecentReport> recent;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RecentReport {
        private Long studyId;
        private String labNo;
        private String patientName;
        private String studyDescription;
        private String modality;
        private LocalDateTime finalisedAt;
        private Double turnaroundHours;
    }
}
