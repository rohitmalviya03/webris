package com.webris.ris.controller;

import com.webris.ris.dto.request.AssignStudyRequest;
import com.webris.ris.dto.response.DoctorResponse;
import com.webris.ris.dto.response.StudyResponse;
import com.webris.ris.security.UserPrincipal;
import com.webris.ris.service.CaseAssignmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/assignments")
@RequiredArgsConstructor
public class CaseAssignmentController {

    private final CaseAssignmentService caseAssignmentService;

    @PostMapping
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN', 'REPORT_APPROVER', 'TECHNICIAN')")
    public ResponseEntity<StudyResponse> assignStudy(
            @Valid @RequestBody AssignStudyRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(caseAssignmentService.assignStudy(request, currentUser));
    }

    @GetMapping("/doctors")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN', 'REPORT_APPROVER', 'TECHNICIAN')")
    public ResponseEntity<List<DoctorResponse>> getAvailableDoctors(
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(caseAssignmentService.getAvailableDoctors(currentUser.getCenterId()));
    }

    @GetMapping("/my-stats")
    @PreAuthorize("hasRole('RADIOLOGIST')")
    public ResponseEntity<com.webris.ris.dto.response.DoctorStatsResponse> getMyStats(
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(caseAssignmentService.getDoctorStats(currentUser.getId()));
    }

    @GetMapping("/my-cases")
    @PreAuthorize("hasRole('RADIOLOGIST')")
    public ResponseEntity<List<StudyResponse>> getMyCases(
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(caseAssignmentService.getDoctorCases(currentUser.getId()));
    }
}
