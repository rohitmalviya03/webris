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
    /** Price per study above the plan's monthly limit (0 = no extra studies allowed). */
    public static final String EXTRA_PREFIX = "EXTRA_";
    /** Monthly price of each extra center (branch) beyond the plan's included centers. */
    public static final String EXTRA_CENTER = "ADDON_EXTRA_CENTER";
    /** Monthly price of each extra radiologist ID beyond the plan's radiologists. */
    public static final String EXTRA_RADIOLOGIST = "ADDON_EXTRA_RADIOLOGIST";
    /** Per-study price for keeping images longer than the included month: STORAGE_<RETENTION>. */
    public static final String STORAGE_PREFIX = "STORAGE_";

    private static final Map<String, BigDecimal> DEFAULTS = Map.ofEntries(
            Map.entry("TRIAL", BigDecimal.ZERO),
            Map.entry("STARTER", new BigDecimal("999")),
            Map.entry("PROFESSIONAL", new BigDecimal("2499")),
            Map.entry("ENTERPRISE", new BigDecimal("5999")),
            Map.entry("WORKSTATION_TRIAL", BigDecimal.ZERO),
            Map.entry("WORKSTATION_STARTER", new BigDecimal("1499")),
            Map.entry("WORKSTATION_PROFESSIONAL", new BigDecimal("4500")),
            Map.entry("WORKSTATION_ENTERPRISE", new BigDecimal("11999")),
            Map.entry("EXTRA_TRIAL", BigDecimal.ZERO),
            Map.entry("EXTRA_STARTER", new BigDecimal("9")),
            Map.entry("EXTRA_PROFESSIONAL", new BigDecimal("8")),
            Map.entry("EXTRA_ENTERPRISE", new BigDecimal("6")),
            Map.entry("ADDON_EXTRA_CENTER", new BigDecimal("1000")),
            Map.entry("ADDON_EXTRA_RADIOLOGIST", new BigDecimal("500")),
            Map.entry("STORAGE_MONTH_6", new BigDecimal("1")),
            Map.entry("STORAGE_YEAR_1", new BigDecimal("2")),
            Map.entry("STORAGE_YEAR_3", new BigDecimal("4")),
            Map.entry("STORAGE_YEAR_5", new BigDecimal("5"))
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
            if (plan == CenterPlan.CUSTOM) continue; // custom plans are priced per center
            out.put(plan.name(), stored.getOrDefault(plan.name(), DEFAULTS.getOrDefault(plan.name(), BigDecimal.ZERO)));
        }
        for (CenterPlan plan : CenterPlan.values()) {
            if (plan == CenterPlan.CUSTOM) continue;
            String code = addonCode(plan);
            out.put(code, stored.getOrDefault(code, DEFAULTS.getOrDefault(code, BigDecimal.ZERO)));
        }
        for (CenterPlan plan : CenterPlan.values()) {
            if (plan == CenterPlan.CUSTOM) continue;
            String code = EXTRA_PREFIX + plan.name();
            out.put(code, stored.getOrDefault(code, DEFAULTS.getOrDefault(code, BigDecimal.ZERO)));
        }
        for (String code : new String[]{EXTRA_CENTER, EXTRA_RADIOLOGIST}) {
            out.put(code, stored.getOrDefault(code, DEFAULTS.getOrDefault(code, BigDecimal.ZERO)));
        }
        for (com.webris.ris.enums.StorageRetention r : com.webris.ris.enums.StorageRetention.values()) {
            if (r == com.webris.ris.enums.StorageRetention.MONTH_1) continue; // included in every plan
            String code = STORAGE_PREFIX + r.name();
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

    /** Charge per study above the monthly limit. Trial never allows extra studies. */
    public BigDecimal extraStudyPrice(CenterPlan plan) {
        if (plan == null || plan == CenterPlan.TRIAL) return BigDecimal.ZERO;
        return getPrices().getOrDefault(EXTRA_PREFIX + plan.name(), BigDecimal.ZERO);
    }

    /** Charge per study for the chosen retention (1 month is free). */
    public BigDecimal storagePricePerStudy(com.webris.ris.enums.StorageRetention r) {
        if (r == null || r == com.webris.ris.enums.StorageRetention.MONTH_1) return BigDecimal.ZERO;
        return getPrices().getOrDefault(STORAGE_PREFIX + r.name(), BigDecimal.ZERO);
    }

    public BigDecimal extraCenterPrice() {
        return getPrices().getOrDefault(EXTRA_CENTER, BigDecimal.ZERO);
    }

    public BigDecimal extraRadiologistPrice() {
        return getPrices().getOrDefault(EXTRA_RADIOLOGIST, BigDecimal.ZERO);
    }

    /** Full monthly charge: plan, workstation add-on, extra centers and extra radiologists. */
    public BigDecimal monthly(CenterPlan plan, boolean workstation, int extraCenters, int extraRadiologists) {
        // Enterprise already has unlimited radiologists, so extra radiologists are never charged there
        int rads = plan == CenterPlan.ENTERPRISE ? 0 : Math.max(0, extraRadiologists);
        return monthly(plan, workstation)
                .add(extraCenterPrice().multiply(BigDecimal.valueOf(Math.max(0, extraCenters))))
                .add(extraRadiologistPrice().multiply(BigDecimal.valueOf(rads)));
    }

    /** Monthly charge for a plan with or without the workstation add-on. */
    public BigDecimal monthly(CenterPlan plan, boolean workstation) {
        BigDecimal total = planPrice(plan);
        return workstation ? total.add(addonPrice(plan)) : total;
    }

    // ── Center-aware prices: a CUSTOM center uses its own terms ──

    private static BigDecimal orZero(BigDecimal v) {
        return v != null ? v : BigDecimal.ZERO;
    }

    public BigDecimal planPrice(com.webris.ris.entity.Center c) {
        return c.onCustomPlan() ? orZero(c.getCustomPlanPrice()) : planPrice(c.getPlan());
    }

    public BigDecimal addonPrice(com.webris.ris.entity.Center c) {
        return c.onCustomPlan() ? orZero(c.getCustomWorkstationPrice()) : addonPrice(c.getPlan());
    }

    public BigDecimal extraStudyPrice(com.webris.ris.entity.Center c) {
        return c.onCustomPlan() ? orZero(c.getCustomExtraStudyPrice()) : extraStudyPrice(c.getPlan());
    }

    /** Full monthly charge of a center as it is set up now. */
    public BigDecimal monthly(com.webris.ris.entity.Center c) {
        BigDecimal total = planPrice(c);
        if (c.usesWorkstation()) total = total.add(addonPrice(c));
        int rads = c.planRadiologists() == 0 ? 0 : c.extraRadiologistCount();
        return total
                .add(extraCenterPrice().multiply(BigDecimal.valueOf(c.extraBranchCount())))
                .add(extraRadiologistPrice().multiply(BigDecimal.valueOf(rads)));
    }
}
