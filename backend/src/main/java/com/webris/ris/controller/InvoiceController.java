package com.webris.ris.controller;

import com.webris.ris.dto.response.PlanInvoiceResponse;
import com.webris.ris.entity.EmailLog;
import com.webris.ris.entity.PlanInvoice;
import com.webris.ris.exception.ResourceNotFoundException;
import com.webris.ris.repository.CenterRepository;
import com.webris.ris.repository.EmailLogRepository;
import com.webris.ris.security.UserPrincipal;
import com.webris.ris.service.CustomerEmailService;
import com.webris.ris.service.InvoiceService;
import com.webris.ris.service.MailService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class InvoiceController {

    private final InvoiceService invoiceService;
    private final CustomerEmailService customerEmailService;
    private final CenterRepository centerRepository;
    private final EmailLogRepository emailLogRepository;
    private final MailService mailService;

    // ── Center admin: own invoices ──────────────────────────────────────────

    @GetMapping("/centers/my/invoices")
    @PreAuthorize("hasRole('CENTER_ADMIN')")
    public ResponseEntity<List<PlanInvoiceResponse>> mine(@AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(invoiceService.forCenter(currentUser.getCenterId()));
    }

    @GetMapping("/centers/my/invoices/{id}/pdf")
    @PreAuthorize("hasRole('CENTER_ADMIN')")
    public ResponseEntity<byte[]> myPdf(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal currentUser) {
        return pdf(invoiceService.getForCenter(id, currentUser.getCenterId()));
    }

    // ── Super admin ─────────────────────────────────────────────────────────

    @GetMapping("/admin/invoices")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<List<PlanInvoiceResponse>> all(@RequestParam(required = false) Long centerId) {
        return ResponseEntity.ok(invoiceService.all(centerId));
    }

    @GetMapping("/admin/invoices/{id}/pdf")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<byte[]> adminPdf(@PathVariable Long id) {
        return pdf(invoiceService.get(id));
    }

    /** Mark paid / unpaid / cancelled, with an optional note (e.g. "UPI ref 1234"). */
    @PostMapping("/admin/invoices/{id}/status")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<PlanInvoiceResponse> setStatus(@PathVariable Long id, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(invoiceService.setStatus(id, body.get("status"), body.get("note")));
    }

    @PostMapping("/admin/invoices/{id}/email")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<Map<String, Object>> resend(@PathVariable Long id) {
        PlanInvoice inv = invoiceService.get(id);
        var center = centerRepository.findById(inv.getCenterId())
                .orElseThrow(() -> new ResourceNotFoundException("Center", "id", inv.getCenterId()));
        customerEmailService.invoice(center, inv);
        return ResponseEntity.ok(Map.of("queued", mailService.configured()));
    }

    /** What emails went out, failed or were skipped. */
    @GetMapping("/admin/emails")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<Map<String, Object>> emails(@RequestParam(required = false) Long centerId) {
        List<EmailLog> list = centerId != null
                ? emailLogRepository.findTop50ByCenterIdOrderByCreatedAtDesc(centerId)
                : emailLogRepository.findTop200ByOrderByCreatedAtDesc();
        return ResponseEntity.ok(Map.of("configured", mailService.configured(), "emails", list));
    }

    private ResponseEntity<byte[]> pdf(PlanInvoice inv) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + inv.getInvoiceNo() + ".pdf\"")
                .body(invoiceService.pdf(inv));
    }
}
