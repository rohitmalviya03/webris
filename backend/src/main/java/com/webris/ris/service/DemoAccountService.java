package com.webris.ris.service;

import com.webris.ris.config.PlanCatalog;
import com.webris.ris.dto.request.CenterRequest;
import com.webris.ris.dto.response.CenterResponse;
import com.webris.ris.dto.response.CreatedCenterResponse;
import com.webris.ris.entity.Center;
import com.webris.ris.entity.PlanInvoice;
import com.webris.ris.enums.SubscriptionStatus;
import com.webris.ris.exception.ResourceNotFoundException;
import com.webris.ris.repository.CenterRepository;
import com.webris.ris.repository.ContactLeadRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Demo (trial) accounts for prospects: made in one step by the super admin, free for a few days, then moved
 * to a paid plan (which raises the first invoice and pauses new work until it is paid).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DemoAccountService {

    private final SuperAdminService superAdminService;
    private final CenterRepository centerRepository;
    private final ContactLeadRepository leadRepository;
    private final InvoiceService invoiceService;
    private final PaymentService paymentService;
    private final CustomerEmailService emails;

    @Transactional
    public CreatedCenterResponse create(Map<String, Object> b) {
        String centerName = req(b, "centerName", "Enter the centre name");
        String email = req(b, "email", "Enter the email for the demo login");
        if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) throw new IllegalArgumentException("Enter a valid email");
        String mobile = req(b, "mobile", "Enter the mobile number");
        String digits = mobile.replaceAll("\\D", "");
        if (digits.length() < 10 || digits.length() > 13) throw new IllegalArgumentException("Enter a valid 10-digit mobile number");
        int days = intOr(b.get("days"), 7);
        if (days < 1 || days > 90) throw new IllegalArgumentException("A demo can run for 1 to 90 days");
        Integer maxStudies = b.get("maxStudies") == null || String.valueOf(b.get("maxStudies")).isBlank() ? null : intOr(b.get("maxStudies"), 100);
        if (maxStudies != null && maxStudies < 0) throw new IllegalArgumentException("Studies cannot be negative");

        CenterRequest r = new CenterRequest();
        r.setName(centerName.trim());
        r.setContactPerson(str(b.get("contactPerson")));
        r.setAdminFullName(str(b.get("contactPerson")) != null ? str(b.get("contactPerson")) : centerName.trim() + " Admin");
        r.setAdminEmail(email.trim());
        r.setAdminMobile(mobile.trim());
        r.setEmail(email.trim());
        r.setPhone(mobile.trim());
        r.setCity(str(b.get("city")));
        r.setMaxStudiesPerMonth(maxStudies);
        r.setWorkstationEnabled(!Boolean.FALSE.equals(bool(b.get("workstation"))));
        r.setSendWelcomeEmail(!Boolean.FALSE.equals(bool(b.get("sendEmail"))));
        r.setEmailPassword(true);
        r.setNotes("Demo account" + (str(b.get("note")) != null ? ": " + str(b.get("note")) : ""));
        CreatedCenterResponse created = superAdminService.createCenter(r, days);

        Object leadId = b.get("leadId");
        if (leadId != null && !String.valueOf(leadId).isBlank()) {
            try {
                leadRepository.findById(Long.valueOf(String.valueOf(leadId))).ifPresent(l -> {
                    l.setStatus("CONTACTED");
                    String note = "Demo account made (" + days + " days), centre code " + created.getCenter().getCode();
                    l.setAdminNote(l.getAdminNote() == null || l.getAdminNote().isBlank() ? note : l.getAdminNote() + " · " + note);
                    leadRepository.save(l);
                });
            } catch (NumberFormatException ignored) {
                // not a lead id; nothing to update
            }
        }
        log.info("Demo account '{}' created for {} days", centerName, days);
        return created;
    }

    /** More days for a demo that is still on the Trial plan. */
    @Transactional
    public CenterResponse extend(Long centerId, int days) {
        if (days < 1 || days > 90) throw new IllegalArgumentException("Add 1 to 90 days");
        Center c = demoCenter(centerId);
        LocalDateTime from = c.getPlanEndDate() != null && c.getPlanEndDate().isAfter(LocalDateTime.now())
                ? c.getPlanEndDate() : LocalDateTime.now();
        c.setPlanEndDate(from.toLocalDate().plusDays(days).atTime(23, 59, 59));
        c.setSubscriptionStatus(SubscriptionStatus.TRIAL);
        return superAdminService.toResponse(centerRepository.save(c));
    }

    /**
     * Moves a demo to a paid plan from today: new plan dates and limits, the first invoice (prepaid, so new work
     * waits for payment), and the payment email with the Razorpay link when online payment is set up.
     */
    @Transactional
    public Map<String, Object> convert(Long centerId, Map<String, Object> b) {
        Center c = demoCenter(centerId);
        String plan = req(b, "plan", "Choose the plan");
        if (!PlanCatalog.exists(plan) || PlanCatalog.TRIAL.equals(plan)) throw new IllegalArgumentException("Choose a paid plan");
        var def = PlanCatalog.of(plan);
        if (!def.active()) throw new IllegalArgumentException("The " + def.label() + " plan is not offered now");
        if (PlanCatalog.CUSTOM.equals(plan)) throw new IllegalArgumentException("For a custom plan, open the centre and set its terms there");
        int months = intOr(b.get("months"), 1);
        if (months < 1 || months > 36) throw new IllegalArgumentException("Choose 1 to 36 months");

        LocalDateTime start = LocalDateTime.now();
        c.setPlan(plan);
        c.setSubscriptionStatus(SubscriptionStatus.ACTIVE);
        c.setPlanStartDate(start);
        c.setPlanEndDate(start.toLocalDate().plusMonths(months).minusDays(1).atTime(23, 59, 59));
        c.setMaxStudiesPerMonth(def.maxStudiesPerMonth());
        if (b.get("workstation") != null) c.setWorkstationEnabled(Boolean.TRUE.equals(bool(b.get("workstation"))));
        if (b.get("extraBranches") != null) c.setExtraBranches(Math.max(0, intOr(b.get("extraBranches"), 0)));
        if (b.get("extraRadiologists") != null) c.setExtraRadiologists(Math.max(0, intOr(b.get("extraRadiologists"), 0)));
        if (c.getNotes() != null && c.getNotes().startsWith("Demo account")) c.setNotes(c.getNotes().replaceFirst("^Demo account", "Converted from demo"));
        centerRepository.save(c);

        PlanInvoice inv = invoiceService.createForNewCenter(c);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("center", superAdminService.toResponse(c));
        r.put("invoiceNo", inv.getInvoiceNo());
        r.put("total", inv.getTotal());
        if (inv.getTotal() != null && inv.getTotal().signum() > 0 && !Boolean.FALSE.equals(bool(b.get("sendEmail")))) {
            try {
                Map<String, Object> sent = paymentService.sendPaymentLink(inv.getId());
                r.put("paymentLink", sent.get("url"));
                r.put("emailed", sent.get("queued"));
            } catch (Exception e) {
                log.warn("Payment link for {} failed ({}); emailing without it", inv.getInvoiceNo(), e.getMessage());
                emails.paymentRequest(c, inv, null);
                r.put("emailed", true);
            }
        }
        log.info("Demo center {} converted to {} for {} month(s), invoice {}", c.getId(), plan, months, inv.getInvoiceNo());
        return r;
    }

    private Center demoCenter(Long id) {
        Center c = centerRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Center", "id", id));
        if (!PlanCatalog.TRIAL.equals(c.getPlan())) throw new IllegalArgumentException(c.getName() + " is not a demo account");
        return c;
    }

    private static String req(Map<String, Object> b, String k, String msg) {
        String v = str(b.get(k));
        if (v == null) throw new IllegalArgumentException(msg);
        return v;
    }

    private static String str(Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).trim();
        return s.isEmpty() ? null : s;
    }

    private static Boolean bool(Object v) {
        if (v == null) return null;
        return v instanceof Boolean x ? x : Boolean.valueOf(String.valueOf(v));
    }

    private static int intOr(Object v, int def) {
        String s = str(v);
        if (s == null) return def;
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Enter a whole number");
        }
    }
}
