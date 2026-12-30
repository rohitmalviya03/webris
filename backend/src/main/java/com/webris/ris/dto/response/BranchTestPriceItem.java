package com.webris.ris.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BranchTestPriceItem {
    private Long testId;
    private String testName;
    private String modality;
    /** Catalog price */
    private BigDecimal defaultPrice;
    /** This branch's price, or null to use the catalog price */
    private BigDecimal branchPrice;
}
