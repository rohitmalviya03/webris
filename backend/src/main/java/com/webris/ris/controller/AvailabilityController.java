package com.webris.ris.controller;

import com.webris.ris.dto.request.AvailabilitySlot;
import com.webris.ris.security.UserPrincipal;
import com.webris.ris.service.AvailabilityService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Weekly reporting hours of a radiologist, addressed by the radiologist's user id. */
@RestController
@RequestMapping("/radiologists")
@RequiredArgsConstructor
public class AvailabilityController {

    private final AvailabilityService availabilityService;

    @GetMapping("/{userId}/availability")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN', 'TECHNICIAN', 'REPORT_APPROVER', 'RADIOLOGIST')")
    public ResponseEntity<List<AvailabilitySlot>> get(@PathVariable Long userId,
                                                      @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(availabilityService.getForUser(userId, currentUser));
    }

    @PutMapping("/{userId}/availability")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'RADIOLOGIST')")
    public ResponseEntity<List<AvailabilitySlot>> replace(@PathVariable Long userId,
                                                          @Valid @RequestBody List<@Valid AvailabilitySlot> slots,
                                                          @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(availabilityService.replaceForUser(userId, slots, currentUser));
    }
}
