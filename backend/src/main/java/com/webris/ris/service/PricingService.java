package com.webris.ris.service;

import com.webris.ris.config.PlanCatalog;

import com.webris.ris.entity.PlanPrice;
import com.webris.ris.repository.PlanPriceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Monthly prices of each plan and add-on, plus the one-time workstation installation charge.
 * Defaults are 10% below Nandico's published rates for the same volume
 * (Starter 300: 900 + 200x9 = 2700; Professional 1000: 4000 + 500x8 = 8000; Enterprise 3000: 18000);
 * the super admin can change any price from the Pricing page.
 */
@Service
@RequiredArgsConstructor
public class PricingService {

    /** One-time charge for setting up the workstation (DICOM viewer + PACS). No monthly charge. */
    public static final String WORKSTATION_INSTALLATION = "WORKSTATION_INSTALLATION";
    /** Price per study above the plan's monthly limit (0 = no extra studies allowed). */
    public static final String EXTRA_PREFIX = "EXTRA_";
    /** One-time charge for each extra center (branch) beyond the plan's included centers. */
    public static final String EXTRA_CENTER = "ADDON_EXTRA_CENTER";
    /** Monthly price of each extra radiologist ID beyond the plan's radiologists. */
    public static final String EXTRA_RADIOLOGIST = "ADDON_EXTRA_RADIOLOGIST";
    /** Per-study price for keeping images longer than the free 10 days: STORAGE_<RETENTION>. */
    public static final String STORAGE_PREFIX = "STORAGE_";

    private static final Map<String, BigDecimal> DEFAULTS = Map.ofEntries(
            Map.entry("TRIAL", BigDecimal.ZERO),
            Map.entry("STARTER", new BigDecimal("2430")),
            Map.entry("PROFESSIONAL", new BigDecimal("7200")),
            Map.entry("ENTERPRISE", new BigDecimal("16200")),
            Map.entry("WORKSTATION_INSTALLATION", new BigDecimal("1499")),
            Map.entry("EXTRA_TRIAL", BigDecimal.ZERO),
            Map.entry("EXTRA_STARTER", new BigDecimal("8.10")),
            Map.entry("EXTRA_PROFESSIONAL", new BigDecimal("7.20")),
            Map.entry("EXTRA_ENTERPRISE", new BigDecimal("5.40")),
            Map.entry("ADDON_EXTRA_CENTER", new BigDecimal("1800")),
            Map.entry("ADDON_EXTRA_RADIOLOGIST", new BigDecimal("450")),
            Map.entry("STORAGE_MONTH_1", new BigDecimal("0.25")),
            Map.entry("STORAGE_MONTH_3", new BigDecimal("0.50")),
            Map.entry("STORAGE_MONTH_6", new BigDecimal("0.90")),
            Map.entry("STORAGE_MONTH_12", new BigDecimal("1.80")),
            Map.entry("STORAGE_MONTH_15", new BigDecimal("2.25")),
            Map.entry("STORAGE_YEAR_1", new BigDecimal("1.80")),
            Map.entry("STORAGE_YEAR_3", new BigDecimal("3.60")),
            Map.entry("STORAGE_YEAR_5", new BigDecimal("4.50"))
    );

    private final PlanPriceRepository repository;
    private final PlanCatalogService planCatalogService;

    /** All price codes in display order: each plan, each plan's extra-study price, then add-ons and storage. */
    @Transactional(readOnly = true)
    public Map<String, BigDecimal> getPrices() {
        Map<String, BigDecimal> stored = new LinkedHashMap<>();
        repository.findAll().forEach(p -> stored.put(p.getCode(), p.getMonthlyPrice()));
        Map<String, BigDecimal> out = new LinkedHashMap<>();
        for (PlanCatalog.PlanDefinition p : PlanCatalog.all()) {
            if (PlanCatalog.CUSTOM.equals(p.plan())) continue; // custom plans are priced per center
            out.put(p.plan(), p.monthlyPrice());
        }
        for (PlanCatalog.PlanDefinition p : PlanCatalog.all()) {
            if (PlanCatalog.CUSTOM.equals(p.plan())) continue;
            out.put(EXTRA_PREFIX + p.plan(), p.extraStudyPrice());
        }
        for (String code : new String[]{EXTRA_CENTER, EXTRA_RADIOLOGIST, WORKSTATION_INSTALLATION}) {
            out.put(code, stored.getOrDefault(code, DEFAULTS.getOrDefault(code, BigDecimal.ZERO)));
        }
        for (com.webris.ris.enums.StorageRetention r : com.webris.ris.enums.StorageRetention.values()) {
            if (r.free()) continue; // 10 days are included in every plan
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
            // Plan prices live on the plan itself; add-ons and storage stay in plan_prices
            if (!planCatalogService.setPrice(code, price)) {
                repository.save(PlanPrice.builder().code(code).monthlyPrice(price).build());
            }
        });
        return getPrices();
    }

    public BigDecimal planPrice(String plan) {
        if (plan == null || PlanCatalog.CUSTOM.equals(plan)) return BigDecimal.ZERO;
        return PlanCatalog.of(plan).monthlyPrice();
    }

    /** The workstation has no monthly charge, only a one-time installation charge. */
    public BigDecimal addonPrice(String plan) {
        return BigDecimal.ZERO;
    }

    /** One-time workstation installation charge (same for every plan). */
    public BigDecimal installationPrice() {
        return getPrices().getOrDefault(WORKSTATION_INSTALLATION, BigDecimal.ZERO);
    }

    /** Charge per study above the monthly limit. Trial never allows extra studies. */
    public BigDecimal extraStudyPrice(String plan) {
        if (plan == null || PlanCatalog.TRIAL.equals(plan) || PlanCatalog.CUSTOM.equals(plan)) return BigDecimal.ZERO;
        return PlanCatalog.of(plan).extraStudyPrice();
    }

    /** Charge per study for the chosen retention (10 days are free). */
    public BigDecimal storagePricePerStudy(com.webris.ris.enums.StorageRetention r) {
        if (r == null || r.free()) return BigDecimal.ZERO;
        return getPrices().getOrDefault(STORAGE_PREFIX + r.name(), BigDecimal.ZERO);
    }

    public BigDecimal extraCenterPrice() {
        return getPrices().getOrDefault(EXTRA_CENTER, BigDecimal.ZERO);
    }

    public BigDecimal extraRadiologistPrice() {
        return getPrices().getOrDefault(EXTRA_RADIOLOGIST, BigDecimal.ZERO);
    }

    /** Full monthly charge: plan and extra radiologists (workstation and extra centers are one-time charges). */
    public BigDecimal monthly(String plan, boolean workstation, int extraCenters, int extraRadiologists) {
        // A plan with unlimited radiologists never charges for extra ones
        int rads = PlanCatalog.of(plan).maxRadiologists() == 0 ? 0 : Math.max(0, extraRadiologists);
        // Extra centers are a one-time charge (see extraCenterPrice), so they are not part of the monthly total
        return monthly(plan, workstation)
                .add(extraRadiologistPrice().multiply(BigDecimal.valueOf(rads)));
    }

    /** Monthly charge for a plan (the workstation adds no monthly charge). */
    public BigDecimal monthly(String plan, boolean workstation) {
        return planPrice(plan);
    }

    // ── Center-aware prices: a CUSTOM center uses its own terms ──

    private static BigDecimal orZero(BigDecimal v) {
        return v != null ? v : BigDecimal.ZERO;
    }

    public BigDecimal planPrice(com.webris.ris.entity.Center c) {
        return c.onCustomPlan() ? orZero(c.getCustomPlanPrice()) : planPrice(c.getPlan());
    }

    public BigDecimal addonPrice(com.webris.ris.entity.Center c) {
        return BigDecimal.ZERO;
    }

    public BigDecimal extraStudyPrice(com.webris.ris.entity.Center c) {
        return c.onCustomPlan() ? orZero(c.getCustomExtraStudyPrice()) : extraStudyPrice(c.getPlan());
    }

    /** Full monthly charge of a center as it is set up now. */
    public BigDecimal monthly(com.webris.ris.entity.Center c) {
        BigDecimal total = planPrice(c);
        int rads = c.planRadiologists() == 0 ? 0 : c.extraRadiologistCount();
        return total.add(extraRadiologistPrice().multiply(BigDecimal.valueOf(rads)));
    }

    /** Recommended prices (10% below Nandico), for the Pricing page's reset button. */
    public Map<String, BigDecimal> defaultPrices() {
        Map<String, BigDecimal> out = new LinkedHashMap<>();
        getPrices().forEach((code, now) -> out.put(code, DEFAULTS.getOrDefault(code, now)));
        return out;
    }
}
