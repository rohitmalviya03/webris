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
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'RECEPTIONIST', 'TECHNICIAN', 'REPORT_APPROVER')")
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
}
