package com.webris.ris.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.webris.ris.dto.response.PlanInvoiceResponse;
import com.webris.ris.entity.Center;
import com.webris.ris.entity.PlanInvoice;
import com.webris.ris.exception.PaymentException;
import com.webris.ris.exception.ResourceNotFoundException;
import com.webris.ris.repository.CenterRepository;
import com.webris.ris.repository.PlanInvoiceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Paying LabNexa invoices: Razorpay payment links (online), and UPI / bank transfer / cheque / cash that the
 * centre reports and LabNexa confirms. An invoice still unpaid after its due date pauses the centre's work
 * (see {@link PaymentLockCache} and PaymentLockInterceptor).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    public static final List<String> OFFLINE_METHODS = List.of("UPI", "BANK_TRANSFER", "CHEQUE", "CASH");
    public static final List<String> ALL_METHODS = List.of("RAZORPAY", "UPI", "BANK_TRANSFER", "CHEQUE", "CASH");

    private final PlanInvoiceRepository repository;
    private final InvoiceService invoiceService;
    private final CenterRepository centerRepository;
    private final RazorpayService razorpay;
    private final PaymentLockCache lockCache;
    private final CustomerEmailService emails;
    private final MailService mailService;
    private final ObjectMapper objectMapper;

    @Value("${app.public-url:https://ris.labnexa.in}") private String appUrl;
    @Value("${app.billing.company:LabNexa}") private String company;
    @Value("${app.billing.upi-id:}") private String upiId;
    @Value("${app.billing.upi-name:LabNexa}") private String upiName;
    @Value("${app.billing.payment-details:}") private String bankDetails;
    @Value("${app.billing.cheque-payee:}") private String chequePayee;
    @Value("${app.billing.cash-note:}") private String cashNote;

    // ── Centre side ─────────────────────────────────────────────────────────

    /** For every centre user: whether work is paused, what is unpaid, and the ways to pay. */
    @Transactional(readOnly = true)
    public Map<String, Object> status(Long centerId) {
        Optional<PlanInvoice> blocking = lockCache.blockingInvoice(centerId);
        List<PlanInvoiceResponse> unpaid = repository.findByCenterIdAndStatus(centerId, "UNPAID").stream()
                .filter(i -> i.getTotal() != null && i.getTotal().signum() > 0)
                .sorted(Comparator.comparing(PlanInvoice::getIssueDate))
                .map(invoiceService::toResponse).toList();
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("locked", blocking.isPresent());
        r.put("lockEnabled", lockCache.enabled());
        r.put("lockImmediate", lockCache.immediate());
        blocking.ifPresent(i -> {
            r.put("blockingInvoiceId", i.getId());
            r.put("blockingInvoiceNo", i.getInvoiceNo());
            r.put("blockingDueDate", i.getDueDate());
            r.put("blockingAmount", i.getTotal());
        });
        r.put("unpaid", unpaid);
        r.put("totalDue", unpaid.stream().map(PlanInvoiceResponse::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add));
        r.put("claimGraceDays", lockCache.claimGraceDays());
        r.put("options", options());
        return r;
    }

    public Map<String, Object> options() {
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("online", razorpay.configured());
        o.put("upiId", upiId);
        o.put("upiName", upiName.isBlank() ? company : upiName);
        o.put("bankDetails", bankDetails);
        o.put("chequePayee", chequePayee.isBlank() ? company : chequePayee);
        o.put("cashNote", cashNote);
        return o;
    }

    /** Razorpay link for the centre's own invoice (made on first use, then reused while it is open). */
    @Transactional
    public Map<String, Object> payOnline(Long invoiceId, Long centerId) {
        PlanInvoice inv = invoiceService.getForCenter(invoiceId, centerId);
        requirePayable(inv);
        String url = ensureLink(inv);
        if ("PAID".equals(inv.getStatus())) return Map.of("paid", true, "invoice", invoiceService.toResponse(inv));
        return Map.of("paid", false, "url", url);
    }

    /** The payer came back from Razorpay with the signed result. */
    @Transactional
    public PlanInvoiceResponse confirmCallback(Long centerId, String linkId, String referenceId, String status,
                                               String paymentId, String signature) {
        PlanInvoice inv = repository.findByRzpLinkId(linkId)
                .orElseThrow(() -> new PaymentException("This payment does not match any invoice. If money was taken, write to hello@labnexa.in."));
        if (!Objects.equals(inv.getCenterId(), centerId)) throw new ResourceNotFoundException("Invoice", "link", linkId);
        if ("PAID".equals(inv.getStatus())) return invoiceService.toResponse(inv);
        if (razorpay.validCallback(linkId, referenceId, status, paymentId, signature) && "paid".equalsIgnoreCase(status)) {
            markPaid(inv, "RAZORPAY", paymentId, inv.getTotal(), LocalDate.now(), "RAZORPAY", null);
            return invoiceService.toResponse(inv);
        }
        // Signature missing or the link is not final yet: ask Razorpay directly
        return refresh(inv);
    }

    /** "I have paid online but it still shows due": ask Razorpay for the link's state. */
    @Transactional
    public PlanInvoiceResponse check(Long invoiceId, Long centerId) {
        PlanInvoice inv = centerId != null ? invoiceService.getForCenter(invoiceId, centerId) : invoiceService.get(invoiceId);
        return refresh(inv);
    }

    /** Payment made by UPI, bank transfer, cheque or cash, reported by the centre for LabNexa to confirm. */
    @Transactional
    public PlanInvoiceResponse submitClaim(Long invoiceId, Long centerId, String by, String method, String ref,
                                           BigDecimal amount, LocalDate paidOn, String note) {
        PlanInvoice inv = invoiceService.getForCenter(invoiceId, centerId);
        requirePayable(inv);
        if (!OFFLINE_METHODS.contains(method)) throw new IllegalArgumentException("Choose how you paid: UPI, bank transfer, cheque or cash");
        String r = trim(ref, 120);
        if (r == null && !"CASH".equals(method)) {
            throw new IllegalArgumentException(switch (method) {
                case "UPI", "BANK_TRANSFER" -> "Enter the UTR / transaction reference number";
                default -> "Enter the cheque number";
            });
        }
        if (amount == null || amount.signum() <= 0) throw new IllegalArgumentException("Enter the amount you paid");
        if (paidOn == null) paidOn = LocalDate.now();
        if (paidOn.isAfter(LocalDate.now().plusDays(1))) throw new IllegalArgumentException("The payment date cannot be in the future");
        inv.setClaimStatus("PENDING");
        inv.setClaimMethod(method);
        inv.setClaimRef(r);
        inv.setClaimAmount(amount.setScale(2, RoundingMode.HALF_UP));
        inv.setClaimPaidOn(paidOn);
        inv.setClaimNote(trim(note, 300));
        inv.setClaimAt(LocalDateTime.now());
        inv.setClaimBy(by);
        inv.setClaimRejectReason(null);
        PlanInvoice saved = repository.save(inv);
        lockCache.invalidate(centerId);
        emails.paymentReported(center(saved), saved);
        return invoiceService.toResponse(saved);
    }

    // ── Super admin ─────────────────────────────────────────────────────────

    /** Emails the centre a payment request: Razorpay link (when set up) plus UPI / bank / cheque details. */
    @Transactional
    public Map<String, Object> sendPaymentLink(Long invoiceId) {
        PlanInvoice inv = invoiceService.get(invoiceId);
        requirePayable(inv);
        String url = razorpay.configured() ? ensureLink(inv) : null;
        Map<String, Object> r = new LinkedHashMap<>();
        if ("PAID".equals(inv.getStatus())) {
            // Razorpay already had the money: it is marked paid now and the receipt goes out instead
            r.put("paid", true);
            return r;
        }
        inv.setLinkSentAt(LocalDateTime.now());
        repository.save(inv);
        emails.paymentRequest(center(inv), inv, url);
        r.put("paid", false);
        r.put("url", url);
        r.put("online", url != null);
        r.put("queued", mailService.configured());
        return r;
    }

    /** LabNexa received the money (any method): marks the invoice paid and sends the receipt. */
    @Transactional
    public PlanInvoiceResponse record(Long invoiceId, String method, String ref, BigDecimal amount, LocalDate paidOn,
                                      String note, String by) {
        PlanInvoice inv = invoiceService.get(invoiceId);
        if ("PAID".equals(inv.getStatus())) throw new IllegalArgumentException("This invoice is already paid");
        if ("CANCELLED".equals(inv.getStatus())) throw new IllegalArgumentException("This invoice is cancelled");
        if (!ALL_METHODS.contains(method)) throw new IllegalArgumentException("Choose the payment method");
        BigDecimal amt = amount != null && amount.signum() > 0 ? amount : inv.getTotal();
        if ("PENDING".equals(inv.getClaimStatus())) inv.setClaimStatus("ACCEPTED");
        markPaid(inv, method, trim(ref, 120), amt, paidOn != null ? paidOn : LocalDate.now(), by, trim(note, 300));
        return invoiceService.toResponse(inv);
    }

    @Transactional
    public PlanInvoiceResponse rejectClaim(Long invoiceId, String reason) {
        PlanInvoice inv = invoiceService.get(invoiceId);
        if (!"PENDING".equals(inv.getClaimStatus())) throw new IllegalArgumentException("There is no reported payment waiting to be checked");
        String why = trim(reason, 300);
        if (why == null) throw new IllegalArgumentException("Say why the payment could not be confirmed");
        inv.setClaimStatus("REJECTED");
        inv.setClaimRejectReason(why);
        PlanInvoice saved = repository.save(inv);
        lockCache.invalidate(saved.getCenterId());
        emails.paymentNotConfirmed(center(saved), saved, why);
        return invoiceService.toResponse(saved);
    }

    @Transactional
    public PlanInvoiceResponse setDueDate(Long invoiceId, LocalDate due) {
        if (due == null) throw new IllegalArgumentException("Choose the new due date");
        PlanInvoice inv = invoiceService.get(invoiceId);
        if (!"UNPAID".equals(inv.getStatus())) throw new IllegalArgumentException("Only an unpaid invoice has a due date to change");
        inv.setDueDate(due);
        PlanInvoice saved = repository.save(inv);
        lockCache.invalidate(saved.getCenterId());
        return invoiceService.toResponse(saved);
    }

    // ── Razorpay webhook ────────────────────────────────────────────────────

    /** payment_link.paid from Razorpay. Returns false when the signature does not match. */
    @Transactional
    public boolean webhook(String rawBody, String signature) {
        if (!razorpay.validWebhook(rawBody, signature)) return false;
        try {
            JsonNode root = objectMapper.readTree(rawBody);
            String event = root.path("event").asText();
            if (!"payment_link.paid".equals(event)) return true;
            String linkId = root.path("payload").path("payment_link").path("entity").path("id").asText(null);
            JsonNode pay = root.path("payload").path("payment").path("entity");
            String paymentId = pay.path("id").asText(null);
            BigDecimal amount = pay.has("amount") ? BigDecimal.valueOf(pay.path("amount").asLong()).movePointLeft(2) : null;
            if (linkId == null) return true;
            repository.findByRzpLinkId(linkId).ifPresentOrElse(inv -> {
                if (!"PAID".equals(inv.getStatus())) {
                    markPaid(inv, "RAZORPAY", paymentId, amount != null ? amount : inv.getTotal(), LocalDate.now(), "RAZORPAY", null);
                    log.info("Invoice {} paid through Razorpay ({})", inv.getInvoiceNo(), paymentId);
                }
            }, () -> log.warn("Razorpay webhook for unknown payment link {}", linkId));
        } catch (Exception e) {
            log.warn("Could not read Razorpay webhook: {}", e.toString());
        }
        return true;
    }

    // ── Internals ───────────────────────────────────────────────────────────

    /** Reuses the open Razorpay link of the invoice, or makes a new one. Marks the invoice paid if Razorpay says so. */
    private String ensureLink(PlanInvoice inv) {
        if (inv.getRzpLinkId() != null) {
            try {
                JsonNode link = razorpay.getLink(inv.getRzpLinkId());
                String st = link.path("status").asText();
                if ("paid".equals(st)) {
                    markPaid(inv, "RAZORPAY", firstPaymentId(link), inv.getTotal(), LocalDate.now(), "RAZORPAY", null);
                    return inv.getRzpLinkUrl();
                }
                if (("created".equals(st) || "partially_paid".equals(st)) && inv.getRzpLinkUrl() != null
                        && link.path("amount").asLong() == paise(inv.getTotal())) {
                    return inv.getRzpLinkUrl();
                }
            } catch (PaymentException e) {
                log.warn("Could not read Razorpay link {} of {}: {}", inv.getRzpLinkId(), inv.getInvoiceNo(), e.getMessage());
            }
        }
        Center c = center(inv);
        String ref = inv.getRzpLinkId() == null ? inv.getInvoiceNo()
                : inv.getInvoiceNo() + "-" + Long.toString(System.currentTimeMillis() / 1000 % 1_000_000, 36);
        Map<String, String> notes = new LinkedHashMap<>();
        notes.put("invoice_no", inv.getInvoiceNo());
        notes.put("invoice_id", String.valueOf(inv.getId()));
        notes.put("center_id", String.valueOf(inv.getCenterId()));
        RazorpayService.Link link = razorpay.createLink(inv.getTotal(), ref,
                company + " RIS invoice " + inv.getInvoiceNo() + (inv.getPlanLabel() != null ? " (" + inv.getPlanLabel() + " plan)" : ""),
                c.getName(), firstNonBlank(c.getEmail(), inv.getBillToEmail()), firstNonBlank(c.getPhone(), inv.getBillToPhone()),
                appUrl + "/center/plan?invoice=" + inv.getId(), notes);
        inv.setRzpLinkId(link.id());
        inv.setRzpLinkUrl(link.url());
        repository.save(inv);
        return link.url();
    }

    private PlanInvoiceResponse refresh(PlanInvoice inv) {
        if (!"PAID".equals(inv.getStatus()) && inv.getRzpLinkId() != null && razorpay.configured()) {
            JsonNode link = razorpay.getLink(inv.getRzpLinkId());
            if ("paid".equals(link.path("status").asText())) {
                markPaid(inv, "RAZORPAY", firstPaymentId(link), inv.getTotal(), LocalDate.now(), "RAZORPAY", null);
            }
        }
        return invoiceService.toResponse(inv);
    }

    private void markPaid(PlanInvoice inv, String method, String ref, BigDecimal amount, LocalDate paidOn, String by, String note) {
        if ("PAID".equals(inv.getStatus())) return;
        inv.setStatus("PAID");
        inv.setPaidAt(LocalDateTime.now());
        inv.setPaymentMethod(method);
        inv.setPaymentRef(ref);
        inv.setPaidAmount(amount);
        inv.setPaidOn(paidOn);
        inv.setRecordedBy(by);
        if (note != null) inv.setPaymentNote(note);
        repository.save(inv);
        lockCache.invalidate(inv.getCenterId());
        emails.paymentReceived(center(inv), inv);
    }

    private static void requirePayable(PlanInvoice inv) {
        if ("PAID".equals(inv.getStatus())) throw new PaymentException("This invoice is already paid");
        if ("CANCELLED".equals(inv.getStatus())) throw new PaymentException("This invoice is cancelled");
        if (inv.getTotal() == null || inv.getTotal().signum() <= 0) throw new PaymentException("Nothing to pay on this invoice");
    }

    private Center center(PlanInvoice inv) {
        return centerRepository.findById(inv.getCenterId())
                .orElseThrow(() -> new ResourceNotFoundException("Center", "id", inv.getCenterId()));
    }

    private static String firstPaymentId(JsonNode link) {
        JsonNode payments = link.path("payments");
        if (payments.isArray() && !payments.isEmpty()) return payments.get(payments.size() - 1).path("payment_id").asText(null);
        return null;
    }

    private static long paise(BigDecimal v) {
        return v.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValue();
    }

    private static String trim(String s, int max) {
        if (s == null || s.isBlank()) return null;
        String t = s.trim();
        return t.length() > max ? t.substring(0, max) : t;
    }

    private static String firstNonBlank(String a, String b) {
        return a != null && !a.isBlank() ? a : b;
    }
}
