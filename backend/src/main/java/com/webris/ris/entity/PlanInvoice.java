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

    /** NEW_CENTER, PLAN_CHANGE */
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

    @Column(name = "created_at") private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
