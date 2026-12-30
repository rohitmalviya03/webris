package com.webris.ris.service;

import com.webris.ris.dto.request.AssignStudyRequest;
import com.webris.ris.dto.response.DoctorResponse;
import com.webris.ris.dto.response.StudyResponse;
import com.webris.ris.entity.Doctor;
import com.webris.ris.entity.Study;
import com.webris.ris.enums.StudyStatus;
import com.webris.ris.exception.ResourceNotFoundException;
import com.webris.ris.repository.DoctorRepository;
import com.webris.ris.repository.StudyRepository;
import com.webris.ris.security.StudyAccessGuard;
import com.webris.ris.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CaseAssignmentService {

    private final StudyRepository studyRepository;
    private final DoctorRepository doctorRepository;
    private final StudyService studyService;
    private final StudyAccessGuard accessGuard;
    private final AvailabilityService availabilityService;
    private final com.webris.ris.repository.ReportRepository reportRepository;

    @Transactional
    public StudyResponse assignStudy(AssignStudyRequest request, UserPrincipal caller) {
        Study study = studyRepository.findById(request.getStudyId())
                .orElseThrow(() -> new ResourceNotFoundException("Study", "id", request.getStudyId()));

        accessGuard.check(study, caller);

        Doctor doctor = doctorRepository.findById(request.getDoctorId())
                .orElseThrow(() -> new ResourceNotFoundException("Doctor", "id", request.getDoctorId()));

        if (!Boolean.TRUE.equals(doctor.getIsActive())) {
            throw new IllegalArgumentException("This radiologist is inactive. Choose another radiologist.");
        }
        // Doctor must belong to the same center as the study
        Long studyCenterId = study.getCenter().getId();
        if (doctor.getCenter() == null || !doctor.getCenter().getId().equals(studyCenterId)) {
            throw new AccessDeniedException("Doctor does not belong to the same center as the study");
        }

        study.setAssignedDoctor(doctor);
        study.setAssignedAt(LocalDateTime.now());
        study.setStatus(StudyStatus.ASSIGNED);
        return studyService.toResponse(studyRepository.save(study));
    }

    /** Active radiologists, those available right now first, then by fewest pending cases. */
    public List<DoctorResponse> getAvailableDoctors(Long centerId) {
        List<com.webris.ris.entity.Doctor> doctors = doctorRepository.findByCenterIdAndIsActiveTrue(centerId);
        java.util.Map<Long, AvailabilityService.Summary> sums =
                availabilityService.summaries(doctors.stream().map(com.webris.ris.entity.Doctor::getId).toList());
        return doctors.stream().map(d -> withAvailability(toDoctorResponse(d), sums.get(d.getId())))
                .sorted(java.util.Comparator.comparing((DoctorResponse r) -> !r.isAvailableNow())
                        .thenComparing(r -> !r.isHasSchedule())
                        .thenComparingInt(DoctorResponse::getPendingCases))
                .toList();
    }

    /** The radiologist's own numbers: pending work, final reports by period, turnaround and hours. */
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public com.webris.ris.dto.response.DoctorStatsResponse getDoctorStats(Long userId) {
        com.webris.ris.entity.Doctor doctor = doctorRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Doctor profile not found for user id: " + userId));
        java.time.LocalDate today = java.time.LocalDate.now();
        LocalDateTime dayStart = today.atStartOfDay();
        LocalDateTime weekStart = today.with(java.time.DayOfWeek.MONDAY).atStartOfDay();
        LocalDateTime monthStart = today.withDayOfMonth(1).atStartOfDay();
        LocalDateTime end = dayStart.plusDays(1);

        List<Study> pending = studyRepository.findByAssignedDoctorIdAndStatusIn(doctor.getId(),
                List.of(StudyStatus.ASSIGNED, StudyStatus.REPORT_PENDING));
        long drafts = pending.stream().filter(st -> st.getStatus() == StudyStatus.REPORT_PENDING).count();
        LocalDateTime oldest = pending.stream().map(Study::getAssignedAt).filter(java.util.Objects::nonNull)
                .min(LocalDateTime::compareTo).orElse(null);

        List<com.webris.ris.entity.Report> month = reportRepository.findFinalBetween(doctor.getId(),
                com.webris.ris.enums.ReportStatus.APPROVED, monthStart, end);
        java.util.function.Predicate<com.webris.ris.entity.Report> since =
                r -> r.getApprovedAt() != null;
        long reportedToday = month.stream().filter(since).filter(r -> !r.getApprovedAt().isBefore(dayStart)).count();
        long reportedWeek = weekStart.isBefore(monthStart)
                ? reportRepository.findFinalBetween(doctor.getId(), com.webris.ris.enums.ReportStatus.APPROVED, weekStart, end).size()
                : month.stream().filter(since).filter(r -> !r.getApprovedAt().isBefore(weekStart)).count();

        java.util.OptionalDouble avg = month.stream()
                .map(this::turnaroundHours).filter(java.util.Objects::nonNull)
                .mapToDouble(Double::doubleValue).average();

        long assignedToday = studyRepository.countByAssignedDoctorIdAndAssignedAtBetween(doctor.getId(), dayStart, end);

        AvailabilityService.Summary hours = availabilityService.summaries(List.of(doctor.getId())).get(doctor.getId());

        // Latest final reports: this month first, else the most recent ever
        List<com.webris.ris.entity.Report> recentSrc = month.isEmpty()
                ? reportRepository.findByDoctorIdAndStatus(doctor.getId(), com.webris.ris.enums.ReportStatus.APPROVED).stream()
                        .filter(since).sorted(java.util.Comparator.comparing(com.webris.ris.entity.Report::getApprovedAt).reversed())
                        .limit(10).toList()
                : month.stream().limit(10).toList();

        return com.webris.ris.dto.response.DoctorStatsResponse.builder()
                .pending(pending.size())
                .drafts(drafts)
                .assignedToday(assignedToday)
                .reportedToday(reportedToday)
                .reportedThisWeek(reportedWeek)
                .reportedThisMonth(month.size())
                .reportedAllTime(reportRepository.countByDoctorIdAndStatus(doctor.getId(), com.webris.ris.enums.ReportStatus.APPROVED))
                .avgTurnaroundHoursThisMonth(avg.isPresent() ? Math.round(avg.getAsDouble() * 10) / 10.0 : null)
                .oldestPendingAssignedAt(oldest)
                .hasSchedule(hours != null && hours.hasSchedule())
                .availableNow(hours != null && hours.availableNow())
                .todayHours(hours != null ? hours.todayHours() : null)
                .nextAvailable(hours != null ? hours.nextAvailable() : null)
                .recent(recentSrc.stream().map(r -> com.webris.ris.dto.response.DoctorStatsResponse.RecentReport.builder()
                        .studyId(r.getStudy().getId())
                        .labNo(r.getStudy().getLabNo())
                        .patientName(r.getStudy().getPatient() != null ? r.getStudy().getPatient().getFullName() : null)
                        .studyDescription(r.getStudy().getStudyDescription())
                        .modality(r.getStudy().getModality() != null ? r.getStudy().getModality().name() : null)
                        .finalisedAt(r.getApprovedAt())
                        .turnaroundHours(turnaroundHours(r))
                        .build()).toList())
                .build();
    }

    private Double turnaroundHours(com.webris.ris.entity.Report r) {
        LocalDateTime from = r.getStudy().getAssignedAt();
        if (from == null || r.getApprovedAt() == null || r.getApprovedAt().isBefore(from)) return null;
        return Math.round(java.time.Duration.between(from, r.getApprovedAt()).toMinutes() / 6.0) / 10.0;
    }

    private static DoctorResponse withAvailability(DoctorResponse r, AvailabilityService.Summary s) {
        if (s == null) return r;
        r.setHasSchedule(s.hasSchedule());
        r.setAvailableNow(s.availableNow());
        r.setTodayHours(s.todayHours());
        r.setNextAvailable(s.nextAvailable());
        r.setWeekly(s.weekly());
        return r;
    }

    public List<StudyResponse> getDoctorCases(Long userId) {
        Doctor doctor = doctorRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Doctor profile not found for user id: " + userId));
        List<StudyStatus> activeStatuses = List.of(
                StudyStatus.ASSIGNED, StudyStatus.REPORT_PENDING, StudyStatus.REPORT_COMPLETED
        );
        return studyRepository.findByAssignedDoctorIdAndStatusIn(doctor.getId(), activeStatuses)
                .stream().map(studyService::toResponse).toList();
    }

    private DoctorResponse toDoctorResponse(Doctor d) {
        List<StudyStatus> activeStatuses = List.of(
                StudyStatus.ASSIGNED, StudyStatus.REPORT_PENDING
        );
        int pending = (int) studyRepository.countByAssignedDoctorIdAndStatusIn(d.getId(), activeStatuses);
        return DoctorResponse.builder()
                .id(d.getId())
                .userId(d.getUser() != null ? d.getUser().getId() : null)
                .name(d.getName())
                .specialization(d.getSpecialization())
                .qualification(d.getQualification())
                .email(d.getEmail())
                .phone(d.getPhone())
                .isActive(d.getIsActive())
                .pendingCases(pending)
                .build();
    }
}
