package com.webris.ris.service;

import com.webris.ris.config.PlanCatalog;
import com.webris.ris.entity.Center;
import com.webris.ris.entity.PlanInvoice;
import com.webris.ris.entity.User;
import com.webris.ris.enums.Role;
import com.webris.ris.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.*;

import static com.webris.ris.service.EmailTemplates.*;

/** The emails LabNexa sends to a center: welcome, plan changes, invoices and renewal reminders. */
@Service
@RequiredArgsConstructor
public class CustomerEmailService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy");

    private final MailService mail;
    private final InvoiceService invoices;
    private final PricingService pricing;
    private final UserRepository userRepository;

    @Value("${app.public-url:https://ris.labnexa.in}")
    private String appUrl;
    @Value("${app.billing.email:hello@labnexa.in}") private String billingEmail;
    @Value("${app.billing.company:LabNexa}") private String company;
    @Value("${app.billing.upi-id:}") private String upiId;
    @Value("${app.billing.payment-details:}") private String bankDetails;
    @Value("${app.billing.cheque-payee:}") private String chequePayee;
    @Value("${app.billing.auto-renew:true}") private boolean autoRenew;
    @Value("${app.billing.renewal-due-days:5}") private int renewalDueDays;

    // ── Emails ──────────────────────────────────────────────────────────────

    /** Sent when the super admin creates a center: sign-in, plan and the first invoice. */
    public void welcome(Center c, String adminName, String adminEmail, String adminMobile, String adminUsername,
                        String plainPassword, boolean includePassword, PlanInvoice invoice) {
        StringBuilder b = new StringBuilder();
        b.append(p("Hello " + esc(firstName(adminName)) + ","));
        b.append(p("Welcome to LabNexa RIS. The account for <b>" + esc(c.getName()) + "</b> is ready, "
                + "and you are its centre admin. Sign in to add your staff, tests, prices and report formats."));
        b.append(button("Sign in to LabNexa RIS", appUrl + "/login"));

        b.append(h2("Your sign-in"));
        List<String[]> login = new ArrayList<>();
        login.add(new String[]{"Address", appUrl});
        login.add(new String[]{"Email", adminEmail});
        if (adminMobile != null && !adminMobile.isBlank()) login.add(new String[]{"Mobile", adminMobile});
        login.add(new String[]{"Username", adminUsername});
        if (includePassword && plainPassword != null) login.add(new String[]{"Temporary password", plainPassword});
        b.append(facts(login));
        b.append(small(includePassword
                ? "You can sign in with your email, mobile or username. Keep this password private and delete this email once you have signed in."
                : "Your password will be shared with you separately by the LabNexa team."));

        b.append(h2("Your plan"));
        b.append(facts(planFacts(c)));

        if (invoice != null) {
            b.append(h2("Invoice"));
            b.append(facts(invoiceFacts(invoice)));
            b.append(small("The invoice is attached as a PDF. You can also download it any time from My Plan in LabNexa RIS."));
            b.append(payPointer(invoice));
        }

        b.append(h2("Getting started"));
        b.append("<ol style='margin:0 0 16px 18px;padding:0;font-size:15px;line-height:1.7'>"
                + "<li>Add your branches and their report headers (logo, address).</li>"
                + "<li>Add your test list and prices.</li>"
                + "<li>Create users: receptionist, technician, radiologists and branch managers.</li>"
                + "<li>Add report templates and register your first patient.</li></ol>");
        b.append(p("Reply to this email or write to <a href='mailto:hello@labnexa.in'>hello@labnexa.in</a> if you need help with set-up."));
        b.append(p("Team LabNexa"));

        mail.sendAfterCommit("WELCOME", c.getId(), recipients(c, adminEmail),
                "Welcome to LabNexa RIS, " + c.getName(),
                layout("Your LabNexa RIS account is ready", "Your account is ready", b.toString()),
                attachment(invoice));
    }

    /** A plan change or renewal was approved: new plan details and its invoice. */
    public void planApproved(Center c, PlanInvoice invoice, String adminNote) {
        StringBuilder b = new StringBuilder();
        b.append(p("Hello,"));
        b.append(p("Your plan change for <b>" + esc(c.getName()) + "</b> is approved and active now."));
        b.append(h2("Your plan"));
        b.append(facts(planFacts(c)));
        if (adminNote != null && !adminNote.isBlank()) b.append(small("Note from LabNexa: " + esc(adminNote)));
        if (invoice != null) {
            b.append(h2("Invoice"));
            b.append(facts(invoiceFacts(invoice)));
            b.append(small("The invoice is attached as a PDF and is also in My Plan."));
            b.append(payPointer(invoice));
        }
        b.append(button("Open My Plan", appUrl + "/center/plan"));
        b.append(p("Team LabNexa"));
        mail.sendAfterCommit("PLAN_APPROVED", c.getId(), recipients(c, null),
                "Your LabNexa RIS plan is updated: " + planLabel(c),
                layout("Your plan change is approved", "Your plan is updated", b.toString()),
                attachment(invoice));
    }

    public void planRejected(Center c, String requestedPlan, String adminNote) {
        StringBuilder b = new StringBuilder();
        b.append(p("Hello,"));
        b.append(p("Your request to move <b>" + esc(c.getName()) + "</b> to the " + esc(requestedPlan)
                + " plan was not approved. Your current plan continues as before."));
        if (adminNote != null && !adminNote.isBlank()) b.append(p("Reason: " + esc(adminNote)));
        b.append(p("Reply to this email if you would like to talk about it."));
        b.append(p("Team LabNexa"));
        mail.sendAfterCommit("PLAN_REJECTED", c.getId(), recipients(c, null),
                "Your LabNexa RIS plan request", layout("About your plan request", "About your plan request", b.toString()), null);
    }

    /** daysLeft = 7 or 1, sent by the daily job. */
    public void renewalReminder(Center c, long daysLeft) {
        String when = daysLeft <= 1 ? "tomorrow" : "in " + daysLeft + " days";
        StringBuilder b = new StringBuilder();
        b.append(p("Hello,"));
        boolean renews = autoRenew && !com.webris.ris.config.PlanCatalog.TRIAL.equals(c.getPlan());
        if (renews) {
            b.append(p("The current period of the LabNexa RIS plan for <b>" + esc(c.getName()) + "</b> ends " + when + ", on <b>"
                    + esc(c.getPlanEndDate().format(DATE)) + "</b>. The plan continues into the next period, and its invoice will be emailed "
                    + "to you that day. Please pay it within " + renewalDueDays + " days to keep adding patients, studies and reports."));
            b.append(facts(planFacts(c)));
            b.append(p("To change your plan before then, open My Plan, or reply to this email."));
        } else {
            b.append(p("The LabNexa RIS plan for <b>" + esc(c.getName()) + "</b> ends " + when + ", on <b>"
                    + esc(c.getPlanEndDate().format(DATE)) + "</b>. After that, new patients and studies cannot be added until the plan is renewed."));
            b.append(facts(planFacts(c)));
            b.append(p("To renew, open My Plan and send a renewal request, or reply to this email."));
        }
        b.append(button("Open My Plan", appUrl + "/center/plan"));
        b.append(p("Team LabNexa"));
        mail.sendAfterCommit("RENEWAL_REMINDER", c.getId(), recipients(c, null),
                "Your LabNexa RIS plan ends " + when,
                layout("Your plan ends " + when, "Your plan ends " + when, b.toString()), null);
    }

    /** Demo (trial) account: sign-in and how long the demo lasts. */
    public void demoWelcome(Center c, String adminName, String adminEmail, String adminMobile, String adminUsername,
                            String plainPassword, boolean includePassword) {
        StringBuilder b = new StringBuilder();
        b.append(p("Hello " + esc(firstName(adminName)) + ","));
        b.append(p("Your LabNexa RIS demo account for <b>" + esc(c.getName()) + "</b> is ready. Try the full workflow: "
                + "register patients, receive images, assign radiologists, write and print reports."));
        b.append(button("Sign in to LabNexa RIS", appUrl + "/login"));
        b.append(h2("Your sign-in"));
        List<String[]> login = new ArrayList<>();
        login.add(new String[]{"Address", appUrl});
        login.add(new String[]{"Email", adminEmail});
        if (adminMobile != null && !adminMobile.isBlank()) login.add(new String[]{"Mobile", adminMobile});
        login.add(new String[]{"Username", adminUsername});
        if (includePassword && plainPassword != null) login.add(new String[]{"Temporary password", plainPassword});
        b.append(facts(login));
        b.append(h2("Your demo"));
        List<String[]> rows = new ArrayList<>();
        if (c.getPlanEndDate() != null) rows.add(new String[]{"Valid till", c.getPlanEndDate().format(DATE)});
        int max = c.getMaxStudiesPerMonth() != null ? c.getMaxStudiesPerMonth() : 0;
        rows.add(new String[]{"Studies", max > 0 ? "Up to " + String.format("%,d", max) : "No limit"});
        rows.add(new String[]{"Cost", "Free"});
        b.append(facts(rows));
        b.append(small("When the demo ends you can still sign in and see your work. To keep going, reply to this email "
                + "or write to <a href='mailto:" + esc(billingEmail) + "'>" + esc(billingEmail) + "</a> and we will move you to a plan."));
        b.append(p("Team LabNexa"));
        mail.sendAfterCommit("DEMO_WELCOME", c.getId(), recipients(c, adminEmail),
                "Your LabNexa RIS demo account is ready",
                layout("Your demo account is ready", "Your demo is ready", b.toString()), null);
    }

    public void planExpired(Center c) {
        if (PlanCatalog.TRIAL.equals(c.getPlan())) {
            StringBuilder d = new StringBuilder();
            d.append(p("Hello,"));
            d.append(p("The LabNexa RIS demo for <b>" + esc(c.getName()) + "</b> ended on " + esc(c.getPlanEndDate().format(DATE))
                    + ". Everything you added is safe and you can still sign in, but new patients and studies are paused."));
            d.append(p("To continue, reply to this email or write to <a href='mailto:" + esc(billingEmail) + "'>" + esc(billingEmail)
                    + "</a>. We will move your account to a plan, with all your data in place."));
            d.append(p("Team LabNexa"));
            mail.sendAfterCommit("DEMO_ENDED", c.getId(), recipients(c, null),
                    "Your LabNexa RIS demo has ended", layout("Your demo has ended", "Your demo has ended", d.toString()), null);
            return;
        }
        StringBuilder b = new StringBuilder();
        b.append(p("Hello,"));
        b.append(p("The LabNexa RIS plan for <b>" + esc(c.getName()) + "</b> ended on " + esc(c.getPlanEndDate().format(DATE))
                + ". Your data is safe, and you can still sign in and print past reports, but new patients and studies cannot be added."));
        b.append(button("Renew from My Plan", appUrl + "/center/plan"));
        b.append(p("Reply to this email if you need help. Team LabNexa"));
        mail.sendAfterCommit("PLAN_EXPIRED", c.getId(), recipients(c, null),
                "Your LabNexa RIS plan has ended", layout("Your plan has ended", "Your plan has ended", b.toString()), null);
    }

    /** Super admin "send again" for any invoice. */
    public void invoice(Center c, PlanInvoice invoice) {
        StringBuilder b = new StringBuilder();
        b.append(p("Hello,"));
        b.append(p("Please find invoice <b>" + esc(invoice.getInvoiceNo()) + "</b> for " + esc(c.getName()) + " attached."));
        b.append(facts(invoiceFacts(invoice)));
        b.append(payPointer(invoice));
        b.append(p("Team LabNexa"));
        mail.sendAfterCommit("INVOICE", c.getId(), recipients(c, null),
                "Invoice " + invoice.getInvoiceNo() + " from LabNexa",
                layout("Invoice " + invoice.getInvoiceNo(), "Invoice " + invoice.getInvoiceNo(), b.toString()),
                attachment(invoice));
    }

    // ── Payments ────────────────────────────────────────────────────────────

    /** "Payment due" with the Razorpay link (when there is one) and the other ways to pay. */
    public void paymentRequest(Center c, PlanInvoice invoice, String payUrl) {
        StringBuilder b = new StringBuilder();
        b.append(p("Hello,"));
        b.append(p("Invoice <b>" + esc(invoice.getInvoiceNo()) + "</b> for <b>" + esc(c.getName()) + "</b> is ready for payment."
                + (PaymentLockCache.isPurchase(invoice) ? " Your plan starts as soon as it is paid."
                   : invoice.getDueDate() != null ? " Please pay by <b>" + esc(invoice.getDueDate().format(DATE)) + "</b>." : "")));
        b.append(facts(invoiceFacts(invoice)));
        if (payUrl != null) {
            b.append(button("Pay " + inr(invoice.getTotal()) + " online", payUrl));
            b.append(small("UPI, debit or credit card, or net banking through Razorpay. The invoice is marked paid as soon as the payment goes through."));
        } else {
            b.append(button("Pay from My Plan", appUrl + "/center/plan"));
        }
        b.append(h2("Other ways to pay"));
        b.append(otherWays(invoice));
        b.append(small("Paid by UPI, bank transfer, cheque or cash? Open My Plan in LabNexa RIS and choose <b>I've paid</b>, "
                + "with the reference number, so we can confirm it quickly."));
        b.append(small(PaymentLockCache.isPurchase(invoice)
                ? "Your plan starts working as soon as this invoice is paid. Until then, new patients, studies and reports are paused."
                : "If it is still unpaid after the due date, new patients, studies and reports are paused until it is paid. "
                  + "Your data stays safe and past reports can still be viewed and printed."));
        b.append(p("Team " + esc(company)));
        mail.sendAfterCommit("PAYMENT_REQUEST", c.getId(), recipients(c, null),
                "Payment due: invoice " + invoice.getInvoiceNo() + " (" + inr(invoice.getTotal()) + ")",
                layout("Invoice " + invoice.getInvoiceNo() + ": " + inr(invoice.getTotal()) + " due",
                        "Payment due: " + inr(invoice.getTotal()), b.toString()),
                attachment(invoice));
    }

    /** Receipt once an invoice is paid, by any method. */
    public void paymentReceived(Center c, PlanInvoice invoice) {
        StringBuilder b = new StringBuilder();
        b.append(p("Hello,"));
        b.append(p("Thank you. We have received the payment for invoice <b>" + esc(invoice.getInvoiceNo()) + "</b>"
                + " for " + esc(c.getName()) + ". Everything in your plan is available."));
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"Invoice", invoice.getInvoiceNo()});
        rows.add(new String[]{"Amount received", inr(invoice.getPaidAmount() != null ? invoice.getPaidAmount() : invoice.getTotal())});
        if (invoice.getPaidOn() != null) rows.add(new String[]{"Paid on", invoice.getPaidOn().format(DATE)});
        if (invoice.getPaymentMethod() != null) rows.add(new String[]{"Paid by", methodLabel(invoice.getPaymentMethod())});
        if (invoice.getPaymentRef() != null) rows.add(new String[]{"Reference", invoice.getPaymentRef()});
        b.append(facts(rows));
        b.append(small("The paid invoice is attached and is also in My Plan."));
        b.append(p("Team " + esc(company)));
        mail.sendAfterCommit("PAYMENT_RECEIVED", c.getId(), recipients(c, null),
                "Payment received: invoice " + invoice.getInvoiceNo(),
                layout("Payment received for " + invoice.getInvoiceNo(), "Payment received", b.toString()),
                attachment(invoice));
    }

    /** To LabNexa: a centre says it paid offline, check and confirm in Invoices. */
    public void paymentReported(Center c, PlanInvoice invoice) {
        StringBuilder b = new StringBuilder();
        b.append(p("<b>" + esc(c.getName()) + "</b> reported a payment for invoice <b>" + esc(invoice.getInvoiceNo()) + "</b>."));
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"Invoice total", inr(invoice.getTotal())});
        rows.add(new String[]{"Paid by", methodLabel(invoice.getClaimMethod())});
        rows.add(new String[]{"Amount", inr(invoice.getClaimAmount())});
        if (invoice.getClaimPaidOn() != null) rows.add(new String[]{"Paid on", invoice.getClaimPaidOn().format(DATE)});
        if (invoice.getClaimRef() != null) rows.add(new String[]{"Reference", invoice.getClaimRef()});
        if (invoice.getClaimNote() != null) rows.add(new String[]{"Note", invoice.getClaimNote()});
        if (invoice.getClaimBy() != null) rows.add(new String[]{"Reported by", invoice.getClaimBy()});
        b.append(facts(rows));
        b.append(button("Check and confirm", appUrl + "/admin/invoices"));
        mail.sendAfterCommit("PAYMENT_REPORTED", c.getId(), List.of(billingEmail),
                "Payment reported: " + c.getName() + ", " + invoice.getInvoiceNo(),
                layout("Payment reported by " + c.getName(), "Payment to confirm", b.toString()), null);
    }

    public void paymentNotConfirmed(Center c, PlanInvoice invoice, String reason) {
        StringBuilder b = new StringBuilder();
        b.append(p("Hello,"));
        b.append(p("We could not confirm the payment you reported for invoice <b>" + esc(invoice.getInvoiceNo()) + "</b>."));
        b.append(facts(List.<String[]>of(new String[]{"Reason", reason},
                new String[]{"Amount due", inr(invoice.getTotal())})));
        b.append(button("Open My Plan", appUrl + "/center/plan"));
        b.append(small("You can report the payment again with the correct details, or reply to this email."));
        b.append(p("Team " + esc(company)));
        mail.sendAfterCommit("PAYMENT_NOT_CONFIRMED", c.getId(), recipients(c, null),
                "Payment not confirmed: invoice " + invoice.getInvoiceNo(),
                layout("We could not confirm your payment", "Payment not confirmed", b.toString()), null);
    }

    private String payPointer(PlanInvoice invoice) {
        if (invoice == null || !"UNPAID".equals(invoice.getStatus()) || invoice.getTotal() == null || invoice.getTotal().signum() <= 0) return "";
        String url = invoice.getRzpLinkUrl() != null ? invoice.getRzpLinkUrl() : appUrl + "/center/plan";
        return button("Pay " + inr(invoice.getTotal()) + " now", url);
    }

    private String otherWays(PlanInvoice invoice) {
        List<String[]> rows = new ArrayList<>();
        if (upiId != null && !upiId.isBlank()) rows.add(new String[]{"UPI", upiId + " (note: " + invoice.getInvoiceNo() + ")"});
        if (bankDetails != null && !bankDetails.isBlank()) rows.add(new String[]{"Bank transfer", bankDetails});
        rows.add(new String[]{"Cheque", "In favour of " + (chequePayee == null || chequePayee.isBlank() ? company : chequePayee)});
        rows.add(new String[]{"Cash", "To the LabNexa team, against a receipt"});
        rows.add(new String[]{"UPI QR code", "In LabNexa RIS: My Plan > Pay now"});
        return facts(rows);
    }

    private static String methodLabel(String m) {
        if (m == null) return "";
        return switch (m) {
            case "RAZORPAY" -> "Online (Razorpay)";
            case "UPI" -> "UPI";
            case "BANK_TRANSFER" -> "Bank transfer";
            case "CHEQUE" -> "Cheque";
            case "CASH" -> "Cash";
            default -> m;
        };
    }

    // ── Pieces ──────────────────────────────────────────────────────────────

    private List<String[]> planFacts(Center c) {
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"Plan", planLabel(c)});
        if (c.getPlanStartDate() != null && c.getPlanEndDate() != null) {
            rows.add(new String[]{"Valid", c.getPlanStartDate().format(DATE) + " to " + c.getPlanEndDate().format(DATE)});
        }
        int max = c.getMaxStudiesPerMonth() != null ? c.getMaxStudiesPerMonth() : 0;
        BigDecimal extra = pricing.extraStudyPrice(c);
        rows.add(new String[]{"Studies per month", max > 0
                ? String.format("%,d", max) + (extra.signum() > 0 ? " (then " + inr(extra) + " per extra study)" : "") : "No limit"});
        rows.add(new String[]{"Centres / branches", String.valueOf(BranchService.allowedBranches(c))});
        rows.add(new String[]{"Radiologists", c.planRadiologists() == 0 ? "Unlimited"
                : String.valueOf(c.planRadiologists() + c.extraRadiologistCount())});
        rows.add(new String[]{"Reporting", c.usesWorkstation() ? "Workstation (DICOM viewer + report)" : "Report editor only"});
        rows.add(new String[]{"Image storage", c.retention().label()});
        rows.add(new String[]{"Monthly charge", inr(pricing.monthly(c))});
        return rows;
    }

    private List<String[]> invoiceFacts(PlanInvoice i) {
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"Invoice number", i.getInvoiceNo()});
        rows.add(new String[]{"Date", i.getIssueDate().format(DATE)});
        if (PaymentLockCache.isPurchase(i) && "UNPAID".equals(i.getStatus())) rows.add(new String[]{"Due", "On receipt (prepaid)"});
        else if (i.getDueDate() != null) rows.add(new String[]{"Due by", i.getDueDate().format(DATE)});
        rows.add(new String[]{"Amount", inr(i.getTotal()) + (i.getTax() != null && i.getTax().signum() > 0 ? " (incl. GST)" : "")});
        rows.add(new String[]{"Status", "PAID".equals(i.getStatus()) ? "Paid" : "Payment due"});
        return rows;
    }

    private List<MailService.Attachment> attachment(PlanInvoice invoice) {
        if (invoice == null) return null;
        return List.of(new MailService.Attachment(invoice.getInvoiceNo() + ".pdf", invoices.pdf(invoice), "application/pdf"));
    }

    /** The center's admins and the center's own email. */
    private Collection<String> recipients(Center c, String extra) {
        Set<String> to = new LinkedHashSet<>();
        if (extra != null) to.add(extra);
        for (User u : userRepository.findByCenterId(c.getId())) {
            if (u.getRole() == Role.CENTER_ADMIN && Boolean.TRUE.equals(u.getIsActive()) && u.getEmail() != null) to.add(u.getEmail());
        }
        if (c.getEmail() != null && !c.getEmail().isBlank()) to.add(c.getEmail());
        return to;
    }

    private static String planLabel(Center c) {
        return c.getPlan() != null ? PlanCatalog.label(c.getPlan()) : "Plan";
    }

    private static String inr(BigDecimal v) {
        BigDecimal x = v != null ? v : BigDecimal.ZERO;
        return x.stripTrailingZeros().scale() <= 0
                ? "₹" + String.format(new Locale("en", "IN"), "%,d", x.longValue())
                : "₹" + String.format(new Locale("en", "IN"), "%,.2f", x);
    }

    private static String firstName(String name) {
        if (name == null || name.isBlank()) return "there";
        String n = name.trim().replaceFirst("(?i)^(dr\\.?|mr\\.?|mrs\\.?|ms\\.?)\\s+", "");
        return n.split("\\s+")[0];
    }
}
