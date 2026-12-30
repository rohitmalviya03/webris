package com.webris.ris.controller;

import com.webris.ris.dto.request.AvailabilitySlot;
import com.webris.ris.security.UserPrincipal;
import com.webris.ris.service.AvailabilityService;
import com.webris.ris.service.SignatureService;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Weekly reporting hours and signature of a radiologist, addressed by the radiologist's user id. */
@RestController
@RequestMapping("/radiologists")
@RequiredArgsConstructor
public class AvailabilityController {

    private final AvailabilityService availabilityService;
    private final SignatureService signatureService;

    /** The signature image, for signed-in users of the same center only (never cached by shared caches). */
    @GetMapping("/{userId}/signature")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN', 'RECEPTIONIST', 'TECHNICIAN', 'REPORT_APPROVER', 'RADIOLOGIST')")
    public ResponseEntity<byte[]> signature(@PathVariable Long userId, @AuthenticationPrincipal UserPrincipal currentUser) {
        return signatureService.get(userId, currentUser)
                .map(s -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(s.getContentType()))
                        .cacheControl(CacheControl.noStore())
                        .header("X-Content-Type-Options", "nosniff")
                        .body(s.getData()))
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/{userId}/signature/status")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'RADIOLOGIST')")
    public ResponseEntity<java.util.Map<String, Object>> signatureStatus(@PathVariable Long userId,
                                                                         @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(signatureService.status(userId, currentUser));
    }

    @PostMapping(value = "/{userId}/signature", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'RADIOLOGIST')")
    public ResponseEntity<java.util.Map<String, Object>> uploadSignature(@PathVariable Long userId,
                                                                         @RequestParam("file") MultipartFile file,
                                                                         @AuthenticationPrincipal UserPrincipal currentUser)
            throws java.io.IOException {
        return ResponseEntity.ok(signatureService.upload(userId, file, currentUser));
    }

    @DeleteMapping("/{userId}/signature")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'RADIOLOGIST')")
    public ResponseEntity<java.util.Map<String, Object>> removeSignature(@PathVariable Long userId,
                                                                         @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(signatureService.remove(userId, currentUser));
    }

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
