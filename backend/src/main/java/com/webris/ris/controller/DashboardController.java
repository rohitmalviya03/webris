package com.webris.ris.controller;

import org.springframework.web.bind.annotation.RequestParam;

import com.webris.ris.dto.response.DashboardResponse;
import com.webris.ris.security.UserPrincipal;
import com.webris.ris.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/dashboard")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN', 'RECEPTIONIST', 'TECHNICIAN', 'REPORT_APPROVER')")
public class DashboardController {

    private final DashboardService dashboardService;
    private final com.webris.ris.service.BranchService branchService;

    @GetMapping
    public ResponseEntity<DashboardResponse> getDashboard(
            @RequestParam(required = false) Long branchId,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        // Branch users always see their own branch; the center admin can pick a branch or see all
        return ResponseEntity.ok(dashboardService.getDashboard(currentUser.getCenterId(),
                branchService.scope(currentUser, branchId)));
    }
}
