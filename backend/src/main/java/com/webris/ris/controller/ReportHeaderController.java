package com.webris.ris.controller;

import com.webris.ris.dto.response.ReportHeaderDto;
import com.webris.ris.security.UserPrincipal;
import com.webris.ris.service.ReportHeaderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

@RestController
@RequiredArgsConstructor
public class ReportHeaderController {

    private final ReportHeaderService service;

    /** Header of a branch (null = main branch), for printing reports and bills. */
    @GetMapping("/branches/header")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN', 'RECEPTIONIST', 'TECHNICIAN', 'REPORT_APPROVER', 'RADIOLOGIST')")
    public ResponseEntity<ReportHeaderDto> get(@RequestParam(required = false) Long branchId,
                                               @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(service.get(currentUser, branchId));
    }

    @PutMapping("/branches/{id}/header")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN')")
    public ResponseEntity<ReportHeaderDto> update(@PathVariable Long id, @Valid @RequestBody ReportHeaderDto body,
                                                  @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(service.update(currentUser, id, body));
    }

    @PostMapping(value = "/branches/{id}/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN')")
    public ResponseEntity<ReportHeaderDto> uploadLogo(@PathVariable Long id, @RequestParam("file") MultipartFile file,
                                                      @AuthenticationPrincipal UserPrincipal currentUser) throws IOException {
        return ResponseEntity.ok(service.uploadLogo(currentUser, id, file));
    }

    @DeleteMapping("/branches/{id}/logo")
    @PreAuthorize("hasAnyRole('CENTER_ADMIN', 'BRANCH_ADMIN')")
    public ResponseEntity<ReportHeaderDto> removeLogo(@PathVariable Long id,
                                                      @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(service.removeLogo(currentUser, id));
    }

    /** Public: the logo image itself, so it shows in printed pages and <img> tags. */
    @GetMapping("/public/branch-logo/{id}")
    public ResponseEntity<byte[]> logo(@PathVariable Long id) {
        return service.logo(id)
                .map(l -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(l.getContentType()))
                        .cacheControl(CacheControl.maxAge(30, TimeUnit.DAYS).cachePublic())
                        .header("X-Content-Type-Options", "nosniff")
                        .body(l.getData()))
                .orElse(ResponseEntity.notFound().build());
    }
}
