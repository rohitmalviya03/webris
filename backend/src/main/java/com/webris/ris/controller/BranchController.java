package com.webris.ris.controller;

import com.webris.ris.dto.request.BranchRequest;
import com.webris.ris.dto.response.BranchResponse;
import com.webris.ris.security.UserPrincipal;
import com.webris.ris.service.BranchService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/branches")
@RequiredArgsConstructor
public class BranchController {

    private final BranchService branchService;

    /** All center users: branches of their center (for choosing a branch on a new study). */
    @GetMapping
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN', 'RECEPTIONIST', 'TECHNICIAN', 'REPORT_APPROVER')")
    public ResponseEntity<List<BranchResponse>> list(@AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(branchService.list(currentUser.getCenterId()));
    }

    @PostMapping
    @PreAuthorize("hasRole('CENTER_ADMIN')")
    public ResponseEntity<BranchResponse> create(@Valid @RequestBody BranchRequest body,
                                                 @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(branchService.create(currentUser.getCenterId(), body));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('CENTER_ADMIN')")
    public ResponseEntity<BranchResponse> update(@PathVariable Long id, @Valid @RequestBody BranchRequest body,
                                                 @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(branchService.update(currentUser.getCenterId(), id, body));
    }

    @PostMapping("/{id}/toggle")
    @PreAuthorize("hasRole('CENTER_ADMIN')")
    public ResponseEntity<BranchResponse> toggle(@PathVariable Long id,
                                                 @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(branchService.toggle(currentUser.getCenterId(), id));
    }

    /** Studies and collection per branch for a date range (defaults to today). */
    @GetMapping("/report")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN')")
    public ResponseEntity<List<com.webris.ris.dto.response.BranchReportRow>> report(
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate from,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate to,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        java.time.LocalDate today = java.time.LocalDate.now();
        java.time.LocalDate f = from != null ? from : today;
        java.time.LocalDate t = to != null ? to : f;
        if (t.isBefore(f)) throw new IllegalArgumentException("'To' date must be on or after 'from' date.");
        return ResponseEntity.ok(branchService.report(currentUser, f, t));
    }

    /** A branch's test prices (catalog price + branch price if set). */
    @GetMapping("/{id}/test-prices")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN', 'RECEPTIONIST')")
    public ResponseEntity<List<com.webris.ris.dto.response.BranchTestPriceItem>> testPrices(
            @PathVariable Long id, @AuthenticationPrincipal UserPrincipal currentUser) {
        if (currentUser.getBranchId() != null && !currentUser.getBranchId().equals(id)) {
            throw new org.springframework.security.access.AccessDeniedException("You can only see your own branch's prices");
        }
        return ResponseEntity.ok(branchService.testPrices(currentUser.getCenterId(), id));
    }

    @PutMapping("/{id}/test-prices")
    @PreAuthorize("hasRole('CENTER_ADMIN')")
    public ResponseEntity<List<com.webris.ris.dto.response.BranchTestPriceItem>> saveTestPrices(
            @PathVariable Long id, @RequestBody List<com.webris.ris.dto.response.BranchTestPriceItem> items,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(branchService.saveTestPrices(currentUser.getCenterId(), id, items));
    }
}
