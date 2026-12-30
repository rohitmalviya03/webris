package com.webris.ris.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PlanInvoiceResponse {
    private Long id;
    private String invoiceNo;
    private Long centerId;
    private String centerName;
    private LocalDate issueDate;
    private LocalDate dueDate;
    private LocalDate periodStart;
    private LocalDate periodEnd;
    private String planLabel;
    private String source;
    private List<Line> lines;
    private BigDecimal subtotal;
    private BigDecimal taxRate;
    private BigDecimal tax;
    private BigDecimal total;
    private String status;
    private LocalDateTime paidAt;
    private String paymentNote;
    private String paymentMethod;
    private String paymentRef;
    private BigDecimal paidAmount;
    private LocalDate paidOn;
    private String recordedBy;
    private String paymentLinkUrl;
    private LocalDateTime linkSentAt;
    private String claimStatus;
    private String claimMethod;
    private String claimRef;
    private BigDecimal claimAmount;
    private LocalDate claimPaidOn;
    private String claimNote;
    private LocalDateTime claimAt;
    private String claimBy;
    private String claimRejectReason;
    /** Unpaid and past its due date */
    private boolean overdue;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Line {
        private String description;
        private BigDecimal quantity;
        private BigDecimal rate;
        private BigDecimal amount;
        /** true for one-time charges */
        private boolean oneTime;
    }
}
