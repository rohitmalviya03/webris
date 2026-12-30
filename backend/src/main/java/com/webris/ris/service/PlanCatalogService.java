package com.webris.ris.service;

import com.webris.ris.config.PlanCatalog;
import com.webris.ris.config.PlanCatalog.PlanDefinition;
import com.webris.ris.entity.SubscriptionPlan;
import com.webris.ris.exception.ResourceNotFoundException;
import com.webris.ris.repository.PlanPriceRepository;
import com.webris.ris.repository.SubscriptionPlanRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/** Super admin's plan list: create, edit, hide or delete plans. Keeps {@link PlanCatalog} in step with the table. */
@Slf4j
@Service
@RequiredArgsConstructor
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class PlanCatalogService implements ApplicationRunner {

    private final SubscriptionPlanRepository repository;
    private final PlanPriceRepository priceRepository;

    /** First start: fill the table with the built-in plans and the prices already set on the Pricing page. */
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (repository.count() == 0) {
            Map<String, BigDecimal> stored = new HashMap<>();
            priceRepository.findAll().forEach(p -> stored.put(p.getCode(), p.getMonthlyPrice()));
            for (PlanDefinition d : PlanCatalog.DEFAULTS) {
                repository.save(SubscriptionPlan.builder()
                        .code(d.plan()).label(d.label()).description(d.description())
                        .maxStudiesPerMonth(d.maxStudiesPerMonth()).defaultDays(d.defaultDays())
                        .maxRadiologists(d.maxRadiologists()).maxCenters(d.maxCenters())
                        .monthlyPrice(stored.getOrDefault(d.plan(), d.monthlyPrice()))
                        .extraStudyPrice(stored.getOrDefault(PricingService.EXTRA_PREFIX + d.plan(), d.extraStudyPrice()))
                        .features(d.features()).active(d.active()).sortOrder(d.sortOrder()).systemPlan(d.system())
                        .build());
            }
            log.info("Plans table filled with the built-in plans");
        }
        reload();
    }

    public void reload() {
        PlanCatalog.replace(repository.findAll().stream().map(PlanCatalogService::toDef).toList());
    }

    @Transactional(readOnly = true)
    public List<SubscriptionPlan> list() {
        List<SubscriptionPlan> all = new ArrayList<>(repository.findAll());
        all.sort(Comparator.comparing(SubscriptionPlan::getSortOrder).thenComparing(SubscriptionPlan::getCode));
        return all;
    }

    /** Plans with how many centers use each (for the Pricing page). */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listWithUsage() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (SubscriptionPlan p : list()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("plan", p);
            m.put("centers", repository.countCentersOnPlan(p.getCode()));
            out.add(m);
        }
        return out;
    }

    @Transactional
    public SubscriptionPlan create(Map<String, Object> body) {
        String code = codeFrom(str(body.get("code")), str(body.get("label")));
        if (repository.existsById(code)) throw new IllegalArgumentException("A plan with the code " + code + " already exists");
        SubscriptionPlan p = SubscriptionPlan.builder().code(code).systemPlan(false).build();
        apply(p, body, true);
        SubscriptionPlan saved = repository.save(p);
        reload();
        return saved;
    }

    @Transactional
    public SubscriptionPlan update(String code, Map<String, Object> body) {
        SubscriptionPlan p = repository.findById(code).orElseThrow(() -> new ResourceNotFoundException("Plan", "code", code));
        apply(p, body, false);
        SubscriptionPlan saved = repository.save(p);
        reload();
        return saved;
    }

    /** Only a plan no center or request has ever used; otherwise hide it (active = false). */
    @Transactional
    public void delete(String code) {
        SubscriptionPlan p = repository.findById(code).orElseThrow(() -> new ResourceNotFoundException("Plan", "code", code));
        if (Boolean.TRUE.equals(p.getSystemPlan())) throw new IllegalArgumentException(p.getLabel() + " is a built-in plan and cannot be deleted. You can hide it instead.");
        long centers = repository.countCentersOnPlan(code);
        if (centers > 0) throw new IllegalArgumentException(centers + " centre" + (centers == 1 ? " is" : "s are") + " on " + p.getLabel()
                + ", so it cannot be deleted. Turn off \"Offer to centres\" to hide it from new centres instead.");
        if (repository.countRequestsWithPlan(code) > 0) throw new IllegalArgumentException(p.getLabel()
                + " appears in past plan requests, so it cannot be deleted. Turn off \"Offer to centres\" to hide it instead.");
        repository.delete(p);
        reload();
    }

    // ── Helpers ─────────────────────────────────────────────────────────────

    private void apply(SubscriptionPlan p, Map<String, Object> b, boolean creating) {
        String label = str(b.get("label"));
        if (label == null) throw new IllegalArgumentException("Enter the plan name");
        if (label.length() > 60) throw new IllegalArgumentException("Keep the plan name under 60 characters");
        p.setLabel(label);
        String desc = str(b.get("description"));
        p.setDescription(desc != null && desc.length() > 300 ? desc.substring(0, 300) : desc);
        p.setMaxStudiesPerMonth(intIn(b.get("maxStudiesPerMonth"), "Studies per month", 0, 10_000_000, creating ? null : p.getMaxStudiesPerMonth()));
        p.setDefaultDays(intIn(b.get("defaultDays"), "Days per period", 1, 3660, creating ? 30 : p.getDefaultDays()));
        p.setMaxRadiologists(intIn(b.get("maxRadiologists"), "Radiologists", 0, 100_000, creating ? null : p.getMaxRadiologists()));
        p.setMaxCenters(intIn(b.get("maxCenters"), "Centres / branches", 1, 100_000, creating ? 1 : p.getMaxCenters()));
        p.setMonthlyPrice(money(b.get("monthlyPrice"), "Monthly price", creating ? null : p.getMonthlyPrice()));
        p.setExtraStudyPrice(money(b.get("extraStudyPrice"), "Price per extra study", creating ? BigDecimal.ZERO : p.getExtraStudyPrice()));
        String features = str(b.get("features"));
        p.setFeatures(features != null && features.length() > 4000 ? features.substring(0, 4000) : features);
        if (b.containsKey("active")) p.setActive(Boolean.TRUE.equals(b.get("active")) || "true".equals(String.valueOf(b.get("active"))));
        else if (creating) p.setActive(true);
        p.setSortOrder(intIn(b.get("sortOrder"), "Order", 0, 100_000, creating ? nextSort() : p.getSortOrder()));
    }

    private int nextSort() {
        return repository.findAll().stream().filter(p -> !Boolean.TRUE.equals(p.getSystemPlan()))
                .mapToInt(SubscriptionPlan::getSortOrder).max().orElse(0) + 10;
    }

    private static String codeFrom(String code, String label) {
        String base = code != null ? code : label;
        if (base == null) throw new IllegalArgumentException("Enter the plan name");
        String c = base.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (c.length() < 2) throw new IllegalArgumentException("Use at least 2 letters or digits in the plan code");
        if (c.length() > 30) c = c.substring(0, 30);
        if (List.of(PlanCatalog.TRIAL, PlanCatalog.CUSTOM).contains(c)) throw new IllegalArgumentException(c + " is a built-in plan code");
        return c;
    }

    private static String str(Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).trim();
        return s.isEmpty() ? null : s;
    }

    private static int intIn(Object v, String name, int min, int max, Integer keep) {
        String s = str(v);
        if (s == null) {
            if (keep != null) return keep;
            throw new IllegalArgumentException("Enter " + name.toLowerCase());
        }
        int n;
        try {
            n = new BigDecimal(s).intValueExact();
        } catch (Exception e) {
            throw new IllegalArgumentException(name + " must be a whole number");
        }
        if (n < min || n > max) throw new IllegalArgumentException(name + " must be between " + min + " and " + max);
        return n;
    }

    private static BigDecimal money(Object v, String name, BigDecimal keep) {
        String s = str(v);
        if (s == null) {
            if (keep != null) return keep;
            throw new IllegalArgumentException("Enter the " + name.toLowerCase());
        }
        try {
            BigDecimal d = new BigDecimal(s.replace(",", "").replace("₹", ""));
            if (d.signum() < 0) throw new IllegalArgumentException(name + " cannot be negative");
            return d.setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(name + " must be a number");
        }
    }

    static PlanDefinition toDef(SubscriptionPlan p) {
        return new PlanDefinition(p.getCode(), p.getLabel(), p.getDescription(),
                n(p.getMaxStudiesPerMonth()), Math.max(1, n(p.getDefaultDays())), n(p.getMaxRadiologists()), Math.max(1, n(p.getMaxCenters())),
                p.getMonthlyPrice() != null ? p.getMonthlyPrice() : BigDecimal.ZERO,
                p.getExtraStudyPrice() != null ? p.getExtraStudyPrice() : BigDecimal.ZERO,
                p.getFeatures(), Boolean.TRUE.equals(p.getActive()), n(p.getSortOrder()), Boolean.TRUE.equals(p.getSystemPlan()));
    }

    private static int n(Integer v) {
        return v != null ? v : 0;
    }

    /** Pricing page saves of plan prices go to the plan itself. */
    @Transactional
    public boolean setPrice(String code, BigDecimal price) {
        boolean extra = code.startsWith(PricingService.EXTRA_PREFIX);
        String plan = extra ? code.substring(PricingService.EXTRA_PREFIX.length()) : code;
        Optional<SubscriptionPlan> p = repository.findById(plan);
        if (p.isEmpty()) return false;
        if (extra) p.get().setExtraStudyPrice(price); else p.get().setMonthlyPrice(price);
        repository.save(p.get());
        reload();
        return true;
    }
}
