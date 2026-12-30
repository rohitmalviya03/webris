package com.webris.ris.controller;

import com.webris.ris.dto.request.PlanReviewRequest;
import com.webris.ris.dto.response.PlanRequestResponse;
import com.webris.ris.enums.PlanRequestStatus;
import com.webris.ris.security.UserPrincipal;
import com.webris.ris.service.PlanService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Super admin: review plan change requests from centers. */
@RestController
@RequestMapping("/admin/plan-requests")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class PlanAdminController {

    private final PlanService planService;

    @GetMapping
    public ResponseEntity<List<PlanRequestResponse>> list(
            @RequestParam(required = false) PlanRequestStatus status) {
        return ResponseEntity.ok(planService.listRequests(status));
    }

    @GetMapping("/pending-count")
    public ResponseEntity<Map<String, Long>> pendingCount() {
        return ResponseEntity.ok(Map.of("count", planService.pendingCount()));
    }

    @PostMapping("/{id}/approve")
    public ResponseEntity<PlanRequestResponse> approve(@PathVariable Long id,
            @Valid @RequestBody(required = false) PlanReviewRequest body,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(planService.approve(id, currentUser.getId(), body));
    }

    @PostMapping("/{id}/reject")
    public ResponseEntity<PlanRequestResponse> reject(@PathVariable Long id,
            @Valid @RequestBody(required = false) PlanReviewRequest body,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(planService.reject(id, currentUser.getId(), body));
    }
}
