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
