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
