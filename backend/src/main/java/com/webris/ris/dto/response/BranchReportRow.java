package com.webris.ris.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Map;

/** One branch in the collection report for a date range. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BranchReportRow {
    private Long branchId;
    private String branchName;
    private boolean main;
    private long studies;
    private long bills;
    private BigDecimal grossAmount;
    private BigDecimal discount;
    private BigDecimal collection;
    /** Net amount per payment mode (CASH, UPI, CARD, …; "OTHER" when not recorded) */
    private Map<String, BigDecimal> byPaymentMode;
}
