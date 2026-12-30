package com.webris.ris.config;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The subscription plans. Kept in the subscription_plans table and edited by the super admin on the Pricing page;
 * this class holds the current list in memory (refreshed by PlanCatalogService on start and after every change)
 * so entities and services can read it without a database call.
 */
public final class PlanCatalog {

    public static final String TRIAL = "TRIAL";
    public static final String STARTER = "STARTER";
    public static final String PROFESSIONAL = "PROFESSIONAL";
    public static final String ENTERPRISE = "ENTERPRISE";
    /** Terms set per center by the super admin (price, limits on the center itself). */
    public static final String CUSTOM = "CUSTOM";

    /**
     * maxRadiologists 0 = unlimited. maxCenters = centers (branches) included. maxStudiesPerMonth 0 = no limit.
     * active = offered for new centers and plan changes; system = TRIAL / CUSTOM, which cannot be deleted.
     */
    public record PlanDefinition(String plan, String label, String description,
                                 int maxStudiesPerMonth, int defaultDays, int maxRadiologists, int maxCenters,
                                 BigDecimal monthlyPrice, BigDecimal extraStudyPrice, String features,
                                 boolean active, int sortOrder, boolean system) {}

    /** Built-in plans, used until the table is loaded and to fill it the first time. */
    public static final List<PlanDefinition> DEFAULTS = List.of(
            new PlanDefinition(TRIAL, "Trial", "Free 30 days, 100 studies/month", 100, 30, 1, 1,
                    BigDecimal.ZERO, BigDecimal.ZERO, null, false, 0, true),
            new PlanDefinition(STARTER, "Starter", "Basic plan, 300 studies/month", 300, 30, 2, 1,
                    new BigDecimal("2430"), new BigDecimal("8.10"), null, true, 10, false),
            new PlanDefinition(PROFESSIONAL, "Professional", "Advanced plan, 1000 studies/month", 1000, 30, 5, 5,
                    new BigDecimal("7200"), new BigDecimal("7.20"), null, true, 20, false),
            new PlanDefinition(ENTERPRISE, "Enterprise", "3000 studies/month, priority support", 3000, 30, 0, 20,
                    new BigDecimal("16200"), new BigDecimal("5.40"), null, true, 30, false),
            new PlanDefinition(CUSTOM, "Custom", "Above 3000 studies/month, terms set for your center", 5000, 30, 0, 20,
                    BigDecimal.ZERO, BigDecimal.ZERO, null, true, 1000, true)
    );

    private static volatile List<PlanDefinition> plans = DEFAULTS;

    private PlanCatalog() {}

    /** Every plan, active or not, in display order. */
    public static List<PlanDefinition> all() {
        return plans;
    }

    /** Plans a center can choose now. */
    public static List<PlanDefinition> offered() {
        return plans.stream().filter(PlanDefinition::active).filter(p -> !TRIAL.equals(p.plan())).toList();
    }

    public static boolean exists(String code) {
        return code != null && plans.stream().anyMatch(p -> p.plan().equals(code));
    }

    /** The plan with this code. A code no longer listed falls back to Starter's limits, so old records still load. */
    public static PlanDefinition of(String code) {
        String c = code != null ? code : STARTER;
        return plans.stream().filter(p -> p.plan().equals(c)).findFirst()
                .orElseGet(() -> {
                    PlanDefinition s = plans.stream().filter(p -> p.plan().equals(STARTER)).findFirst().orElse(DEFAULTS.get(1));
                    return new PlanDefinition(c, c.charAt(0) + c.substring(1).toLowerCase().replace('_', ' '), null,
                            s.maxStudiesPerMonth(), s.defaultDays(), s.maxRadiologists(), s.maxCenters(),
                            BigDecimal.ZERO, BigDecimal.ZERO, null, false, 9999, false);
                });
    }

    public static String label(String code) {
        return of(code).label();
    }

    /** Position of the plan from lowest (0) to highest, by display order. */
    public static int rank(String code) {
        List<PlanDefinition> list = plans;
        for (int i = 0; i < list.size(); i++) if (list.get(i).plan().equals(code)) return i;
        return -1;
    }

    /** Called by PlanCatalogService after loading or changing plans. */
    public static void replace(List<PlanDefinition> fresh) {
        List<PlanDefinition> copy = new ArrayList<>(fresh);
        copy.sort(Comparator.comparingInt(PlanDefinition::sortOrder).thenComparing(PlanDefinition::plan));
        plans = List.copyOf(copy);
    }
}
