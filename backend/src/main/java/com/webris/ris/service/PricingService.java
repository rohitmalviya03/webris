package com.webris.ris.service;

import com.webris.ris.entity.PlanPrice;
import com.webris.ris.enums.CenterPlan;
import com.webris.ris.repository.PlanPriceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Monthly prices: each plan, and the workstation add-on for each plan (WORKSTATION_<PLAN>).
 * Defaults are set near Nandico's published cloud PACS rates (about Rs 6-9 per case);
 * the super admin can change any price from the Pricing page.
 */
@Service
@RequiredArgsConstructor
public class PricingService {

    public static final String WORKSTATION_PREFIX = "WORKSTATION_";

    private static final Map<String, BigDecimal> DEFAULTS = Map.of(
            "TRIAL", BigDecimal.ZERO,
            "STARTER", new BigDecimal("999"),
            "PROFESSIONAL", new BigDecimal("2499"),
            "ENTERPRISE", new BigDecimal("5999"),
            "WORKSTATION_TRIAL", BigDecimal.ZERO,
            "WORKSTATION_STARTER", new BigDecimal("1499"),
            "WORKSTATION_PROFESSIONAL", new BigDecimal("4500"),
            "WORKSTATION_ENTERPRISE", new BigDecimal("11999")
    );

    private final PlanPriceRepository repository;

    public static String addonCode(CenterPlan plan) {
        return WORKSTATION_PREFIX + plan.name();
    }

    /** All price codes in display order: each plan, then each plan's workstation add-on. */
    @Transactional(readOnly = true)
    public Map<String, BigDecimal> getPrices() {
        Map<String, BigDecimal> stored = new LinkedHashMap<>();
        repository.findAll().forEach(p -> stored.put(p.getCode(), p.getMonthlyPrice()));
        Map<String, BigDecimal> out = new LinkedHashMap<>();
        for (CenterPlan plan : CenterPlan.values()) {
            out.put(plan.name(), stored.getOrDefault(plan.name(), DEFAULTS.getOrDefault(plan.name(), BigDecimal.ZERO)));
        }
        for (CenterPlan plan : CenterPlan.values()) {
            String code = addonCode(plan);
            out.put(code, stored.getOrDefault(code, DEFAULTS.getOrDefault(code, BigDecimal.ZERO)));
        }
        return out;
    }

    @Transactional
    public Map<String, BigDecimal> updatePrices(Map<String, BigDecimal> prices) {
        Map<String, BigDecimal> known = getPrices();
        prices.forEach((code, price) -> {
            if (!known.containsKey(code)) {
                throw new IllegalArgumentException("Unknown price code: " + code);
            }
            if (price == null || price.signum() < 0) {
                throw new IllegalArgumentException("Price for " + code + " must be zero or more");
            }
            repository.save(PlanPrice.builder().code(code).monthlyPrice(price).build());
        });
        return getPrices();
    }

    public BigDecimal planPrice(CenterPlan plan) {
        return getPrices().getOrDefault(plan.name(), BigDecimal.ZERO);
    }

    public BigDecimal addonPrice(CenterPlan plan) {
        return getPrices().getOrDefault(addonCode(plan), BigDecimal.ZERO);
    }

    /** Monthly charge for a plan with or without the workstation add-on. */
    public BigDecimal monthly(CenterPlan plan, boolean workstation) {
        BigDecimal total = planPrice(plan);
        return workstation ? total.add(addonPrice(plan)) : total;
    }
}
