package com.webris.ris.controller;

import com.webris.ris.entity.SubscriptionPlan;
import com.webris.ris.service.PlanCatalogService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Super admin: the plans offered to centres (create, edit, hide, delete). */
@RestController
@RequestMapping("/admin/plans")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class PlanCatalogController {

    private final PlanCatalogService service;

    @GetMapping
    public ResponseEntity<List<Map<String, Object>>> list() {
        return ResponseEntity.ok(service.listWithUsage());
    }

    @PostMapping
    public ResponseEntity<SubscriptionPlan> create(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.create(body));
    }

    @PutMapping("/{code}")
    public ResponseEntity<SubscriptionPlan> update(@PathVariable String code, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.update(code, body));
    }

    @DeleteMapping("/{code}")
    public ResponseEntity<Map<String, Object>> delete(@PathVariable String code) {
        service.delete(code);
        return ResponseEntity.ok(Map.of("deleted", code));
    }
}
