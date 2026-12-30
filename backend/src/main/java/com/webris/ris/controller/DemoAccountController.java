package com.webris.ris.controller;

import com.webris.ris.dto.response.CenterResponse;
import com.webris.ris.dto.response.CreatedCenterResponse;
import com.webris.ris.service.DemoAccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Super admin: demo (trial) accounts for prospects. */
@RestController
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class DemoAccountController {

    private final DemoAccountService service;

    @PostMapping("/admin/demo-accounts")
    public ResponseEntity<CreatedCenterResponse> create(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.create(body));
    }

    @PostMapping("/admin/centers/{id}/demo/extend")
    public ResponseEntity<CenterResponse> extend(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        Object d = body.get("days");
        int days;
        try {
            days = d == null ? 7 : Integer.parseInt(String.valueOf(d).trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Enter the number of days");
        }
        return ResponseEntity.ok(service.extend(id, days));
    }

    @PostMapping("/admin/centers/{id}/demo/convert")
    public ResponseEntity<Map<String, Object>> convert(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.convert(id, body));
    }
}
