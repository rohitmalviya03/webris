package com.webris.ris.controller;

import com.webris.ris.dto.request.BillingRequest;
import com.webris.ris.dto.response.BillingResponse;
import com.webris.ris.security.UserPrincipal;
import com.webris.ris.service.BillingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/billing")
@RequiredArgsConstructor
public class BillingController {

    private final BillingService billingService;
    private final com.webris.ris.service.BranchService branchService;

    @PostMapping
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN', 'RECEPTIONIST')")
    public ResponseEntity<BillingResponse> createBilling(
            @Valid @RequestBody BillingRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(billingService.createBilling(request, currentUser));
    }

    /** Invoices of the caller's center, newest first. */
    @GetMapping
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN', 'RECEPTIONIST')")
    public ResponseEntity<org.springframework.data.domain.Page<BillingResponse>> listBilling(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) Long branchId,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        var pageable = org.springframework.data.domain.PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200),
                org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC, "createdAt"));
        return ResponseEntity.ok(billingService.listForCenter(currentUser.getCenterId(), pageable,
                branchService.scope(currentUser, branchId)));
    }

    @GetMapping("/study/{studyId}")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN', 'RECEPTIONIST')")
    public ResponseEntity<BillingResponse> getBillingByStudy(
            @PathVariable Long studyId,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(billingService.getBillingByStudy(studyId, currentUser));
    }
}
