package com.webris.ris.security;

import com.webris.ris.entity.Doctor;
import com.webris.ris.entity.Study;
import com.webris.ris.enums.Role;
import com.webris.ris.repository.ReportRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * Single tenant check for a study and everything hanging off it (report, billing, templates).
 *  - The study must belong to the caller's center. A caller without a center is denied.
 *  - A RADIOLOGIST must also be the assigned doctor or the author of the study's report.
 */
@Component
@RequiredArgsConstructor
public class StudyAccessGuard {

    private final ReportRepository reportRepository;

    public void check(Study study, UserPrincipal caller) {
        if (caller.getCenterId() == null || study.getCenter() == null
                || !study.getCenter().getId().equals(caller.getCenterId())) {
            throw new AccessDeniedException("Study does not belong to your center");
        }
        if (Role.RADIOLOGIST.name().equals(caller.getRole())
                && !isUser(study.getAssignedDoctor(), caller)
                && reportRepository.findByStudyId(study.getId())
                        .filter(r -> isUser(r.getDoctor(), caller)).isEmpty()) {
            throw new AccessDeniedException("Study is not assigned to you");
        }
    }

    private boolean isUser(Doctor doctor, UserPrincipal caller) {
        return doctor != null && doctor.getUser() != null
                && doctor.getUser().getId().equals(caller.getId());
    }
}
