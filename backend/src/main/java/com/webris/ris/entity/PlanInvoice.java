package com.webris.ris.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** A LabNexa invoice to a center for its plan and add-ons. Lines are kept as JSON so old invoices never change. */
@Entity
@Table(name = "plan_invoices", indexes = @Index(name = "idx_invoice_center", columnList = "center_id"))
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PlanInvoice {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "invoice_no", nullable = false, unique = true, length = 30)
    private String invoiceNo;

    @Column(name = "center_id", nullable = false)
    private Long centerId;

    /** Bill-to details as they were on the invoice date */
    @Column(name = "bill_to_name", length = 200) private String billToName;
    @Column(name = "bill_to_contact", length = 200) private String billToContact;
    @Column(name = "bill_to_address", length = 500) private String billToAddress;
    @Column(name = "bill_to_email", length = 200) private String billToEmail;
    @Column(name = "bill_to_phone", length = 40) private String billToPhone;

    @Column(name = "issue_date", nullable = false) private LocalDate issueDate;
    @Column(name = "due_date") private LocalDate dueDate;
    @Column(name = "period_start") private LocalDate periodStart;
    @Column(name = "period_end") private LocalDate periodEnd;

    @Column(name = "plan_label", length = 60) private String planLabel;

    /** NEW_CENTER, PLAN_CHANGE, RENEWAL */
    @Column(name = "source", length = 20) private String source;
    @Column(name = "plan_request_id") private Long planRequestId;

    @Lob
    @Column(name = "lines_json", columnDefinition = "TEXT", nullable = false)
    private String linesJson;

    @Column(precision = 12, scale = 2, nullable = false) private BigDecimal subtotal;
    @Column(name = "tax_rate", precision = 5, scale = 2) private BigDecimal taxRate;
    @Column(precision = 12, scale = 2) private BigDecimal tax;
    @Column(precision = 12, scale = 2, nullable = false) private BigDecimal total;

    /** UNPAID, PAID, CANCELLED */
    @Column(length = 20, nullable = false)
    @Builder.Default
    private String status = "UNPAID";

    @Column(name = "paid_at") private LocalDateTime paidAt;
    @Column(name = "payment_note", length = 300) private String paymentNote;

    // ── Payment ─────────────────────────────────────────────────────────────
    /** RAZORPAY, UPI, BANK_TRANSFER, CHEQUE, CASH */
    @Column(name = "payment_method", length = 20) private String paymentMethod;
    /** Razorpay payment id, UTR, cheque number or receipt number */
    @Column(name = "payment_ref", length = 120) private String paymentRef;
    @Column(name = "paid_amount", precision = 12, scale = 2) private BigDecimal paidAmount;
    @Column(name = "paid_on") private LocalDate paidOn;
    /** Who marked it paid: RAZORPAY or the super admin's username */
    @Column(name = "recorded_by", length = 100) private String recordedBy;

    /** Razorpay payment link for this invoice */
    @Column(name = "rzp_link_id", length = 60) private String rzpLinkId;
    @Column(name = "rzp_link_url", length = 300) private String rzpLinkUrl;
    @Column(name = "link_sent_at") private LocalDateTime linkSentAt;

    /** The centre says it has paid offline (UPI / bank / cheque / cash); LabNexa checks and confirms. PENDING or REJECTED */
    @Column(name = "claim_status", length = 20) private String claimStatus;
    @Column(name = "claim_method", length = 20) private String claimMethod;
    @Column(name = "claim_ref", length = 120) private String claimRef;
    @Column(name = "claim_amount", precision = 12, scale = 2) private BigDecimal claimAmount;
    @Column(name = "claim_paid_on") private LocalDate claimPaidOn;
    @Column(name = "claim_note", length = 300) private String claimNote;
    @Column(name = "claim_at") private LocalDateTime claimAt;
    @Column(name = "claim_by", length = 100) private String claimBy;
    @Column(name = "claim_reject_reason", length = 300) private String claimRejectReason;

    @Column(name = "created_at") private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
