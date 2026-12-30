package com.webris.ris.controller;

import com.webris.ris.dto.request.ContactLeadRequest;
import com.webris.ris.entity.ContactLead;
import com.webris.ris.exception.RateLimitException;
import com.webris.ris.exception.ResourceNotFoundException;
import com.webris.ris.repository.ContactLeadRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@RestController
@RequiredArgsConstructor
@Slf4j
public class PublicContactController {

    private static final int MAX_PER_HOUR = 5;
    private static final Set<String> STATUSES = Set.of("NEW", "CONTACTED", "CLOSED");

    private final ContactLeadRepository repository;
    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    /** Public: quote / demo request from the home page. */
    @PostMapping("/public/contact")
    public ResponseEntity<Map<String, Object>> submit(@Valid @RequestBody ContactLeadRequest req, HttpServletRequest http) {
        if (req.getWebsite() != null && !req.getWebsite().isBlank()) {
            return ResponseEntity.ok(Map.of("ok", true)); // bot filled the hidden field; drop silently
        }
        throttle(clientIp(http));
        ContactLead lead = repository.save(ContactLead.builder()
                .name(req.getName().trim())
                .centerName(req.getCenterName().trim())
                .city(trim(req.getCity()))
                .phone(req.getPhone().trim())
                .email(trim(req.getEmail()))
                .casesPerMonth(req.getCasesPerMonth().trim())
                .branches(trim(req.getBranches()))
                .modalities(req.getModalities() == null || req.getModalities().isEmpty()
                        ? null : String.join(",", req.getModalities()))
                .needsViewer(trim(req.getNeedsViewer()))
                .message(trim(req.getMessage()))
                .product(req.getProduct() == null || req.getProduct().isBlank() ? "RIS" : req.getProduct())
                .source(trim(req.getSource()))
                .build());
        log.info("New contact lead {} from {}", lead.getId(), lead.getCenterName());
        return ResponseEntity.ok(Map.of("ok", true));
    }

    @GetMapping("/admin/leads")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<List<ContactLead>> list(@RequestParam(required = false) String status) {
        return ResponseEntity.ok(status == null || status.isBlank()
                ? repository.findAllByOrderByCreatedAtDesc()
                : repository.findByStatusOrderByCreatedAtDesc(status));
    }

    @GetMapping("/admin/leads/new-count")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<Map<String, Long>> newCount() {
        return ResponseEntity.ok(Map.of("count", repository.countByStatus("NEW")));
    }

    @PatchMapping("/admin/leads/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ContactLead> update(@PathVariable Long id, @RequestBody Map<String, String> body) {
        ContactLead lead = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Lead", "id", id));
        String status = body.get("status");
        if (status != null) {
            if (!STATUSES.contains(status)) throw new IllegalArgumentException("Unknown status");
            lead.setStatus(status);
        }
        if (body.containsKey("adminNote")) {
            String note = body.get("adminNote");
            lead.setAdminNote(note == null ? null : note.substring(0, Math.min(note.length(), 1000)));
        }
        return ResponseEntity.ok(repository.save(lead));
    }

    private void throttle(String ip) {
        long now = System.currentTimeMillis();
        if (hits.size() > 10_000) hits.clear();
        Deque<Long> q = hits.computeIfAbsent(ip, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && now - q.peekFirst() > 3_600_000L) q.pollFirst();
            if (q.size() >= MAX_PER_HOUR) {
                throw new RateLimitException("Too many requests from your network. Please try again in an hour.");
            }
            q.addLast(now);
        }
    }

    private static String clientIp(HttpServletRequest http) {
        String real = http.getHeader("X-Real-IP");
        if (real != null && !real.isBlank()) return real.trim();
        String fwd = http.getHeader("X-Forwarded-For");
        if (fwd != null && !fwd.isBlank()) return fwd.split(",")[0].trim();
        return http.getRemoteAddr();
    }

    private static String trim(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
