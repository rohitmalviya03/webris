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

/** Monthly prices for plans and the workstation add-on. Missing prices count as 0. */
@Service
@RequiredArgsConstructor
public class PricingService {

    public static final String WORKSTATION_ADDON = "WORKSTATION_ADDON";

    private final PlanPriceRepository repository;

    /** All price codes in display order: each plan, then the add-on. */
    @Transactional(readOnly = true)
    public Map<String, BigDecimal> getPrices() {
        Map<String, BigDecimal> stored = new LinkedHashMap<>();
        repository.findAll().forEach(p -> stored.put(p.getCode(), p.getMonthlyPrice()));
        Map<String, BigDecimal> out = new LinkedHashMap<>();
        for (CenterPlan plan : CenterPlan.values()) {
            out.put(plan.name(), stored.getOrDefault(plan.name(), BigDecimal.ZERO));
        }
        out.put(WORKSTATION_ADDON, stored.getOrDefault(WORKSTATION_ADDON, BigDecimal.ZERO));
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

    public BigDecimal addonPrice() {
        return getPrices().getOrDefault(WORKSTATION_ADDON, BigDecimal.ZERO);
    }

    /** Monthly charge for a plan with or without the workstation add-on. */
    public BigDecimal monthly(CenterPlan plan, boolean workstation) {
        BigDecimal total = planPrice(plan);
        return workstation ? total.add(addonPrice()) : total;
    }
}
