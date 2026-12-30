package com.webris.ris.controller;

import com.webris.ris.dto.request.DeletionActionRequest;
import com.webris.ris.dto.request.DeletionRequestCreate;
import com.webris.ris.dto.request.DeletionReview;
import com.webris.ris.dto.response.DeletionRequestResponse;
import com.webris.ris.enums.DeletionRequestStatus;
import com.webris.ris.enums.DeletionTarget;
import com.webris.ris.security.UserPrincipal;
import com.webris.ris.service.DeletionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class DeletionController {

    private final DeletionService deletionService;

    /** CENTER_ADMIN (any record) or BRANCH_ADMIN (own branch): permanently delete a patient, study or report. */
    @PostMapping("/deletions/{type}/{id}")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN')")
    public ResponseEntity<DeletionService.DeletionResult> delete(
            @PathVariable DeletionTarget type, @PathVariable Long id,
            @Valid @RequestBody DeletionActionRequest body,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        boolean images = body.getDeleteImages() == null || body.getDeleteImages();
        return ResponseEntity.ok(deletionService.delete(type, id, body.getReason().trim(), images, currentUser));
    }

    /** Other center users: ask the branch manager (or center admin) to delete a record. */
    @PostMapping("/deletion-requests")
    @PreAuthorize("hasAnyRole('RECEPTIONIST', 'TECHNICIAN', 'REPORT_APPROVER', 'RADIOLOGIST', 'BRANCH_ADMIN')")
    public ResponseEntity<DeletionRequestResponse> createRequest(
            @Valid @RequestBody DeletionRequestCreate body,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(deletionService.createRequest(body, currentUser));
    }

    @GetMapping("/deletion-requests/mine")
    @PreAuthorize("hasAnyRole('RECEPTIONIST', 'TECHNICIAN', 'REPORT_APPROVER', 'RADIOLOGIST', 'BRANCH_ADMIN')")
    public ResponseEntity<List<DeletionRequestResponse>> mine(@AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(deletionService.listMine(currentUser));
    }

    @DeleteMapping("/deletion-requests/{id}")
    @PreAuthorize("hasAnyRole('RECEPTIONIST', 'TECHNICIAN', 'REPORT_APPROVER', 'RADIOLOGIST', 'BRANCH_ADMIN')")
    public ResponseEntity<Void> cancel(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal currentUser) {
        deletionService.cancel(id, currentUser);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/deletion-requests")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN')")
    public ResponseEntity<List<DeletionRequestResponse>> list(
            @RequestParam(required = false) DeletionRequestStatus status,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(deletionService.listForReviewer(currentUser, status));
    }

    @GetMapping("/deletion-requests/pending-count")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN')")
    public ResponseEntity<Map<String, Long>> pendingCount(@AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(Map.of("count", deletionService.pendingCount(currentUser)));
    }

    @PostMapping("/deletion-requests/{id}/approve")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN')")
    public ResponseEntity<DeletionService.DeletionResult> approve(
            @PathVariable Long id, @Valid @RequestBody(required = false) DeletionReview body,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        String note = body != null ? body.getNote() : null;
        boolean images = body == null || body.getDeleteImages() == null || body.getDeleteImages();
        return ResponseEntity.ok(deletionService.approve(id, note, images, currentUser));
    }

    @PostMapping("/deletion-requests/{id}/reject")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN')")
    public ResponseEntity<DeletionRequestResponse> reject(
            @PathVariable Long id, @Valid @RequestBody(required = false) DeletionReview body,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(deletionService.reject(id, body != null ? body.getNote() : null, currentUser));
    }
}
