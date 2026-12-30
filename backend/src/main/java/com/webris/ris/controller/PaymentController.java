package com.webris.ris.controller;

import com.webris.ris.dto.response.PlanInvoiceResponse;
import com.webris.ris.security.UserPrincipal;
import com.webris.ris.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    // ── Centre ──────────────────────────────────────────────────────────────

    /** Every centre user: is work paused, what is due, how to pay. */
    @GetMapping("/centers/my/payment-status")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Map<String, Object>> status(@AuthenticationPrincipal UserPrincipal user) {
        if (user.getCenterId() == null) return ResponseEntity.ok(Map.of("locked", false));
        return ResponseEntity.ok(paymentService.status(user.getCenterId()));
    }

    /** Razorpay payment link for one of the centre's invoices. */
    @PostMapping("/centers/my/invoices/{id}/pay-online")
    @PreAuthorize("hasRole('CENTER_ADMIN')")
    public ResponseEntity<Map<String, Object>> payOnline(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(paymentService.payOnline(id, user.getCenterId()));
    }

    /** The page Razorpay sends the payer back to passes its signed parameters here. */
    @PostMapping("/centers/my/invoices/razorpay-return")
    @PreAuthorize("hasRole('CENTER_ADMIN')")
    public ResponseEntity<PlanInvoiceResponse> razorpayReturn(@RequestBody Map<String, String> b,
                                                              @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(paymentService.confirmCallback(user.getCenterId(),
                b.get("razorpay_payment_link_id"), b.get("razorpay_payment_link_reference_id"),
                b.get("razorpay_payment_link_status"), b.get("razorpay_payment_id"), b.get("razorpay_signature")));
    }

    @PostMapping("/centers/my/invoices/{id}/check-payment")
    @PreAuthorize("hasRole('CENTER_ADMIN')")
    public ResponseEntity<PlanInvoiceResponse> check(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(paymentService.check(id, user.getCenterId()));
    }

    /** "I've paid" by UPI, bank transfer, cheque or cash. */
    @PostMapping("/centers/my/invoices/{id}/report-payment")
    @PreAuthorize("hasRole('CENTER_ADMIN')")
    public ResponseEntity<PlanInvoiceResponse> report(@PathVariable Long id, @RequestBody Map<String, String> b,
                                                      @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(paymentService.submitClaim(id, user.getCenterId(), user.getUsername(),
                b.get("method"), b.get("reference"), amount(b.get("amount")), date(b.get("paidOn")), b.get("note")));
    }

    // ── Razorpay ────────────────────────────────────────────────────────────

    @PostMapping("/public/razorpay/webhook")
    public ResponseEntity<Map<String, Object>> webhook(@RequestBody String body,
                                                       @RequestHeader(value = "X-Razorpay-Signature", required = false) String sig) {
        boolean ok = paymentService.webhook(body, sig);
        return ok ? ResponseEntity.ok(Map.of("ok", true)) : ResponseEntity.badRequest().body(Map.of("ok", false));
    }

    // ── Super admin ─────────────────────────────────────────────────────────

    @PostMapping("/admin/invoices/{id}/payment-link")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<Map<String, Object>> sendLink(@PathVariable Long id) {
        return ResponseEntity.ok(paymentService.sendPaymentLink(id));
    }

    @PostMapping("/admin/invoices/{id}/record-payment")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<PlanInvoiceResponse> record(@PathVariable Long id, @RequestBody Map<String, String> b,
                                                      @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(paymentService.record(id, b.get("method"), b.get("reference"),
                amount(b.get("amount")), date(b.get("paidOn")), b.get("note"), user.getUsername()));
    }

    @PostMapping("/admin/invoices/{id}/reject-payment")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<PlanInvoiceResponse> reject(@PathVariable Long id, @RequestBody Map<String, String> b) {
        return ResponseEntity.ok(paymentService.rejectClaim(id, b.get("reason")));
    }

    @PostMapping("/admin/invoices/{id}/check-payment")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<PlanInvoiceResponse> adminCheck(@PathVariable Long id) {
        return ResponseEntity.ok(paymentService.check(id, null));
    }

    @PostMapping("/admin/invoices/{id}/due-date")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<PlanInvoiceResponse> dueDate(@PathVariable Long id, @RequestBody Map<String, String> b) {
        return ResponseEntity.ok(paymentService.setDueDate(id, date(b.get("dueDate"))));
    }

    private static BigDecimal amount(String v) {
        if (v == null || v.isBlank()) return null;
        try {
            return new BigDecimal(v.replace(",", "").replace("₹", "").trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Enter the amount as a number, e.g. 11800");
        }
    }

    private static LocalDate date(String v) {
        if (v == null || v.isBlank()) return null;
        try {
            return LocalDate.parse(v.trim());
        } catch (Exception e) {
            throw new IllegalArgumentException("Enter the date as YYYY-MM-DD");
        }
    }
}
