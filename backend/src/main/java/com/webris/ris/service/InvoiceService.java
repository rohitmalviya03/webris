package com.webris.ris.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.webris.ris.config.PlanCatalog;
import com.webris.ris.dto.response.PlanInvoiceResponse;
import com.webris.ris.dto.response.PlanInvoiceResponse.Line;
import com.webris.ris.entity.Center;
import com.webris.ris.entity.PlanInvoice;
import com.webris.ris.entity.PlanUpgradeRequest;
import com.webris.ris.exception.ResourceNotFoundException;
import com.webris.ris.repository.CenterRepository;
import com.webris.ris.repository.PlanInvoiceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** LabNexa's invoices to centers: created when a center is set up and when a plan change is approved. */
@Service
@RequiredArgsConstructor
public class InvoiceService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy");

    private final PlanInvoiceRepository repository;
    private final CenterRepository centerRepository;
    private final PricingService pricingService;
    private final ObjectMapper objectMapper;
    private final PaymentLockCache lockCache;

    @Value("${app.billing.company:LabNexa}") private String company;
    @Value("${app.billing.address:}") private String companyAddress;
    @Value("${app.billing.email:hello@labnexa.in}") private String companyEmail;
    @Value("${app.billing.gstin:}") private String gstin;
    @Value("${app.billing.gst-rate:18}") private BigDecimal gstRate;
    @Value("${app.billing.payment-details:}") private String paymentDetails;
    @Value("${app.billing.upi-id:}") private String upiId;

    // ── Create ──────────────────────────────────────────────────────────────

    /** First invoice of a new center: its plan for the chosen period plus set-up charges. */
    @Transactional
    public PlanInvoice createForNewCenter(Center c) {
        int months = months(c.getPlanStartDate(), c.getPlanEndDate());
        List<Line> lines = planLines(c, months);
        if (c.usesWorkstation()) lines.add(oneTime("Workstation installation (DICOM viewer)", 1, pricingService.installationPrice()));
        if (c.extraBranchCount() > 0) {
            lines.add(oneTime("Extra centres / branches", c.extraBranchCount(), pricingService.extraCenterPrice()));
        }
        return save(c, lines, "NEW_CENTER", null, months, LocalDate.now());
    }

    /** Invoice for an approved plan change or renewal. Call after the center has been updated. */
    @Transactional
    public PlanInvoice createForPlanChange(PlanUpgradeRequest r, Center c, int months) {
        List<Line> lines = planLines(c, months);
        if (Boolean.TRUE.equals(r.getRequestedWorkstation()) && Boolean.FALSE.equals(r.getCurrentWorkstation())) {
            lines.add(oneTime("Workstation installation (DICOM viewer)", 1, pricingService.installationPrice()));
        }
        int added = (r.getRequestedExtraBranches() != null ? r.getRequestedExtraBranches() : 0)
                - (r.getCurrentExtraBranches() != null ? r.getCurrentExtraBranches() : 0);
        if (added > 0) lines.add(oneTime("Extra centres / branches added", added, pricingService.extraCenterPrice()));
        return save(c, lines, "PLAN_CHANGE", r.getId(), months, LocalDate.now());
    }

    /**
     * Invoice for the next period of a running plan (prepaid). Call after the center's dates are moved to the new period.
     * Payable until dueDate; after that the centre's new work is paused.
     */
    @Transactional
    public PlanInvoice createForRenewal(Center c, int months, LocalDate dueDate) {
        return save(c, planLines(c, months), "RENEWAL", null, months, dueDate);
    }

    private List<Line> planLines(Center c, int months) {
        List<Line> lines = new ArrayList<>();
        String label = planLabel(c);
        String period = c.getPlanStartDate() != null && c.getPlanEndDate() != null
                ? " (" + c.getPlanStartDate().format(DATE) + " to " + c.getPlanEndDate().format(DATE) + ")" : "";
        lines.add(line(label + " plan, " + months + " month" + (months == 1 ? "" : "s") + period,
                months, pricingService.planPrice(c), false));
        int rads = c.planRadiologists() == 0 ? 0 : c.extraRadiologistCount();
        if (rads > 0) {
            lines.add(line("Extra radiologists (" + rads + " × " + months + " month" + (months == 1 ? "" : "s") + ")",
                    rads * months, pricingService.extraRadiologistPrice(), false));
        }
        return lines;
    }

    private PlanInvoice save(Center c, List<Line> lines, String source, Long requestId, int months, LocalDate dueDate) {
        BigDecimal subtotal = lines.stream().map(Line::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        boolean gst = gstin != null && !gstin.isBlank();
        BigDecimal rate = gst ? gstRate : BigDecimal.ZERO;
        BigDecimal tax = subtotal.multiply(rate).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        LocalDate today = LocalDate.now();
        String json;
        try {
            json = objectMapper.writeValueAsString(lines);
        } catch (Exception e) {
            throw new IllegalStateException("Could not save invoice lines", e);
        }
        PlanInvoice inv = PlanInvoice.builder()
                .invoiceNo(nextNumber())
                .centerId(c.getId())
                .billToName(c.getName())
                .billToContact(c.getContactPerson())
                .billToAddress(Stream.of(c.getAddress(), c.getCity(), c.getState(), c.getPincode())
                        .filter(s -> s != null && !s.isBlank()).collect(Collectors.joining(", ")))
                .billToEmail(c.getEmail())
                .billToPhone(c.getPhone())
                .issueDate(today)
                .dueDate(dueDate != null ? dueDate : today)
                .periodStart(c.getPlanStartDate() != null ? c.getPlanStartDate().toLocalDate() : today)
                .periodEnd(c.getPlanEndDate() != null ? c.getPlanEndDate().toLocalDate() : today.plusMonths(months))
                .planLabel(planLabel(c))
                .source(source)
                .planRequestId(requestId)
                .linesJson(json)
                .subtotal(subtotal)
                .taxRate(rate)
                .tax(tax)
                .total(subtotal.add(tax))
                .build();
        return repository.save(inv);
    }

    /** LNX-2026-0001, LNX-2026-0002, … counted per year. */
    private String nextNumber() {
        String prefix = "LNX-" + LocalDate.now().getYear() + "-";
        long n = repository.countByInvoiceNoStartingWith(prefix) + 1;
        String no = prefix + String.format("%04d", n);
        while (repository.findByInvoiceNo(no).isPresent()) no = prefix + String.format("%04d", ++n);
        return no;
    }

    // ── Read / update ───────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<PlanInvoiceResponse> forCenter(Long centerId) {
        return repository.findByCenterIdOrderByIssueDateDescIdDesc(centerId).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<PlanInvoiceResponse> all(Long centerId) {
        List<PlanInvoice> list = centerId != null
                ? repository.findByCenterIdOrderByIssueDateDescIdDesc(centerId)
                : repository.findTop300ByOrderByIdDesc();
        return list.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public PlanInvoice get(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Invoice", "id", id));
    }

    /** For a center user: only that center's invoices. */
    @Transactional(readOnly = true)
    public PlanInvoice getForCenter(Long id, Long centerId) {
        PlanInvoice inv = get(id);
        if (!Objects.equals(inv.getCenterId(), centerId)) throw new ResourceNotFoundException("Invoice", "id", id);
        return inv;
    }

    @Transactional
    public PlanInvoiceResponse setStatus(Long id, String status, String note) {
        if (!List.of("PAID", "UNPAID", "CANCELLED").contains(status)) throw new IllegalArgumentException("Unknown status");
        PlanInvoice inv = get(id);
        inv.setStatus(status);
        inv.setPaidAt("PAID".equals(status) ? LocalDateTime.now() : null);
        if (!"PAID".equals(status)) {
            inv.setPaymentMethod(null); inv.setPaymentRef(null); inv.setPaidAmount(null); inv.setPaidOn(null); inv.setRecordedBy(null);
        }
        if (note != null) inv.setPaymentNote(note.length() > 300 ? note.substring(0, 300) : note);
        PlanInvoice saved = repository.save(inv);
        lockCache.invalidate(saved.getCenterId());
        return toResponse(saved);
    }

    public PlanInvoiceResponse toResponse(PlanInvoice i) {
        String centerName = centerRepository.findById(i.getCenterId()).map(Center::getName).orElse(i.getBillToName());
        return PlanInvoiceResponse.builder()
                .id(i.getId()).invoiceNo(i.getInvoiceNo()).centerId(i.getCenterId()).centerName(centerName)
                .issueDate(i.getIssueDate()).dueDate(i.getDueDate())
                .periodStart(i.getPeriodStart()).periodEnd(i.getPeriodEnd())
                .planLabel(i.getPlanLabel()).source(i.getSource()).lines(lines(i))
                .subtotal(i.getSubtotal()).taxRate(i.getTaxRate()).tax(i.getTax()).total(i.getTotal())
                .status(i.getStatus()).paidAt(i.getPaidAt()).paymentNote(i.getPaymentNote())
                .paymentMethod(i.getPaymentMethod()).paymentRef(i.getPaymentRef()).paidAmount(i.getPaidAmount())
                .paidOn(i.getPaidOn()).recordedBy(i.getRecordedBy())
                .paymentLinkUrl(i.getRzpLinkUrl()).linkSentAt(i.getLinkSentAt())
                .claimStatus(i.getClaimStatus()).claimMethod(i.getClaimMethod()).claimRef(i.getClaimRef())
                .claimAmount(i.getClaimAmount()).claimPaidOn(i.getClaimPaidOn()).claimNote(i.getClaimNote())
                .claimAt(i.getClaimAt()).claimBy(i.getClaimBy()).claimRejectReason(i.getClaimRejectReason())
                .overdue("UNPAID".equals(i.getStatus()) && i.getDueDate() != null && i.getDueDate().isBefore(LocalDate.now())
                        && i.getTotal() != null && i.getTotal().signum() > 0)
                .build();
    }

    public List<Line> lines(PlanInvoice i) {
        try {
            return objectMapper.readValue(i.getLinesJson(), new TypeReference<List<Line>>() {});
        } catch (Exception e) {
            return List.of();
        }
    }

    // ── PDF ─────────────────────────────────────────────────────────────────

    public byte[] pdf(PlanInvoice inv) {
        boolean gst = inv.getTax() != null && inv.getTax().signum() > 0;
        Color ink = new Color(16, 33, 46), slate = new Color(78, 96, 108), steel = new Color(44, 110, 143), film = new Color(230, 236, 239);
        Font h1 = new Font(Font.HELVETICA, 20, Font.BOLD, ink);
        Font bold = new Font(Font.HELVETICA, 10, Font.BOLD, ink);
        Font normal = new Font(Font.HELVETICA, 10, Font.NORMAL, ink);
        Font muted = new Font(Font.HELVETICA, 9, Font.NORMAL, slate);
        Font head = new Font(Font.HELVETICA, 9, Font.BOLD, Color.WHITE);

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document d = new Document(PageSize.A4, 48, 48, 48, 48);
            PdfWriter.getInstance(d, out);
            d.open();

            // From / title
            PdfPTable top = new PdfPTable(new float[]{1.3f, 1f});
            top.setWidthPercentage(100);
            PdfPCell from = cell(null);
            from.addElement(new Paragraph(company, new Font(Font.HELVETICA, 16, Font.BOLD, ink)));
            if (!companyAddress.isBlank()) from.addElement(new Paragraph(companyAddress, muted));
            from.addElement(new Paragraph(companyEmail, muted));
            if (gst) from.addElement(new Paragraph("GSTIN: " + gstin, muted));
            top.addCell(from);
            PdfPCell title = cell(null);
            title.setHorizontalAlignment(Element.ALIGN_RIGHT);
            Paragraph t = new Paragraph(gst ? "TAX INVOICE" : "INVOICE", h1);
            t.setAlignment(Element.ALIGN_RIGHT);
            title.addElement(t);
            for (String s : List.of("No. " + inv.getInvoiceNo(), "Date " + inv.getIssueDate().format(DATE),
                    "Due " + (PaymentLockCache.isPurchase(inv) ? "on receipt" : inv.getDueDate() != null ? inv.getDueDate().format(DATE) : "-"),
                    "Status " + inv.getStatus())) {
                Paragraph p = new Paragraph(s, normal);
                p.setAlignment(Element.ALIGN_RIGHT);
                title.addElement(p);
            }
            top.addCell(title);
            d.add(top);
            d.add(new Paragraph(" "));

            // Bill to
            d.add(new Paragraph("Bill to", muted));
            d.add(new Paragraph(nz(inv.getBillToName()), bold));
            for (String s : Stream.of(inv.getBillToContact(), inv.getBillToAddress(),
                    Stream.of(inv.getBillToEmail(), inv.getBillToPhone()).filter(v -> v != null && !v.isBlank())
                            .collect(Collectors.joining("   "))).filter(v -> v != null && !v.isBlank()).toList()) {
                d.add(new Paragraph(s, normal));
            }
            if (inv.getPeriodStart() != null && inv.getPeriodEnd() != null) {
                d.add(new Paragraph("Service period: " + inv.getPeriodStart().format(DATE) + " to " + inv.getPeriodEnd().format(DATE), muted));
            }
            d.add(new Paragraph(" "));

            // Lines
            PdfPTable t2 = new PdfPTable(new float[]{5f, 1f, 1.5f, 1.6f});
            t2.setWidthPercentage(100);
            for (String hdr : List.of("Description", "Qty", "Rate (₹)", "Amount (₹)")) {
                PdfPCell c = new PdfPCell(new Phrase(hdr.replace("₹", "Rs."), head));
                c.setBackgroundColor(ink);
                c.setBorder(Rectangle.NO_BORDER);
                c.setPadding(6);
                if (!hdr.equals("Description")) c.setHorizontalAlignment(Element.ALIGN_RIGHT);
                t2.addCell(c);
            }
            for (Line l : lines(inv)) {
                t2.addCell(row(l.getDescription() + (l.isOneTime() ? " (one-time)" : ""), normal, film, false));
                t2.addCell(row(qty(l.getQuantity()), normal, film, true));
                t2.addCell(row(money(l.getRate()), normal, film, true));
                t2.addCell(row(money(l.getAmount()), normal, film, true));
            }
            d.add(t2);

            // Totals
            PdfPTable tot = new PdfPTable(new float[]{5f, 2f});
            tot.setWidthPercentage(55);
            tot.setHorizontalAlignment(Element.ALIGN_RIGHT);
            tot.setSpacingBefore(8);
            tot.addCell(row("Subtotal", normal, null, false));
            tot.addCell(row("Rs. " + money(inv.getSubtotal()), normal, null, true));
            if (gst) {
                tot.addCell(row("GST " + inv.getTaxRate().stripTrailingZeros().toPlainString() + "%", normal, null, false));
                tot.addCell(row("Rs. " + money(inv.getTax()), normal, null, true));
            }
            PdfPCell tl = row("Total", new Font(Font.HELVETICA, 11, Font.BOLD, ink), null, false);
            PdfPCell tv = row("Rs. " + money(inv.getTotal()), new Font(Font.HELVETICA, 11, Font.BOLD, steel), null, true);
            tl.setBorderWidthTop(1f); tv.setBorderWidthTop(1f);
            tl.setBorderColorTop(ink); tv.setBorderColorTop(ink);
            tot.addCell(tl);
            tot.addCell(tv);
            d.add(tot);
            d.add(new Paragraph(" "));

            if ("PAID".equals(inv.getStatus())) {
                d.add(new Paragraph("Paid" + (inv.getPaidOn() != null ? " on " + inv.getPaidOn().format(DATE) : "")
                        + (inv.getPaymentMethod() != null ? " by " + inv.getPaymentMethod().replace('_', ' ').toLowerCase() : "")
                        + (inv.getPaymentRef() != null ? " (ref " + inv.getPaymentRef() + ")" : ""), bold));
                d.add(new Paragraph(" "));
            } else {
                d.add(new Paragraph("How to pay", bold));
                if (inv.getRzpLinkUrl() != null) d.add(new Paragraph("Pay online (UPI, card, net banking): " + inv.getRzpLinkUrl(), normal));
                if (!upiId.isBlank()) d.add(new Paragraph("UPI: " + upiId + "  (add " + inv.getInvoiceNo() + " in the note)", normal));
                if (!paymentDetails.isBlank()) d.add(new Paragraph(paymentDetails, normal));
                d.add(new Paragraph("Or sign in to LabNexa RIS and open My Plan > Pay now.", muted));
                d.add(new Paragraph(" "));
            }
            d.add(new Paragraph("Image storage chosen above the included period is billed per study at the end of each month.", muted));
            d.add(new Paragraph("Questions about this invoice: " + companyEmail, muted));
            d.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Could not create the invoice PDF: " + e.getMessage(), e);
        }
    }

    // ── Helpers ─────────────────────────────────────────────────────────────

    public static int months(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null || !end.isAfter(start)) return 1;
        long m = ChronoUnit.MONTHS.between(start.toLocalDate(), end.toLocalDate().plusDays(1));
        return (int) Math.max(1, m);
    }

    private static String planLabel(Center c) {
        return PlanCatalog.all().stream().filter(p -> p.plan() == c.getPlan()).map(PlanCatalog.PlanDefinition::label)
                .findFirst().orElse(c.getPlan() != null ? c.getPlan().name() : "Plan");
    }

    private static Line line(String desc, int qty, BigDecimal rate, boolean oneTime) {
        BigDecimal r = rate != null ? rate : BigDecimal.ZERO;
        return Line.builder().description(desc).quantity(BigDecimal.valueOf(qty)).rate(r)
                .amount(r.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP)).oneTime(oneTime).build();
    }

    private static Line oneTime(String desc, int qty, BigDecimal rate) {
        return line(desc, qty, rate, true);
    }

    private static PdfPCell cell(Phrase p) {
        PdfPCell c = p != null ? new PdfPCell(p) : new PdfPCell();
        c.setBorder(Rectangle.NO_BORDER);
        return c;
    }

    private static PdfPCell row(String text, Font f, Color line, boolean right) {
        PdfPCell c = new PdfPCell(new Phrase(text, f));
        c.setBorder(line != null ? Rectangle.BOTTOM : Rectangle.NO_BORDER);
        if (line != null) c.setBorderColor(line);
        c.setPadding(6);
        if (right) c.setHorizontalAlignment(Element.ALIGN_RIGHT);
        return c;
    }

    private static String money(BigDecimal v) {
        return String.format("%,.2f", v != null ? v : BigDecimal.ZERO);
    }

    private static String qty(BigDecimal v) {
        return v == null ? "" : v.stripTrailingZeros().toPlainString();
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
