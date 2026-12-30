package com.webris.ris.config;

import com.webris.ris.enums.CenterPlan;

import java.util.Arrays;
import java.util.List;

/**
 * Default settings for each subscription plan.
 * Super admins can still override the study limit and dates per center.
 */
public final class PlanCatalog {

    /** maxRadiologists 0 = unlimited. Every plan includes one center (the main branch). */
    public record PlanDefinition(CenterPlan plan, String label, String description,
                                 int maxStudiesPerMonth, int defaultDays, int maxRadiologists) {}

    private static final List<PlanDefinition> PLANS = List.of(
            new PlanDefinition(CenterPlan.TRIAL, "Trial",
                    "Free 30 days, 100 studies/month", 100, 30, 1),
            new PlanDefinition(CenterPlan.STARTER, "Starter",
                    "Basic plan, 300 studies/month", 300, 30, 2),
            new PlanDefinition(CenterPlan.PROFESSIONAL, "Professional",
                    "Advanced plan, 1000 studies/month", 1000, 30, 5),
            new PlanDefinition(CenterPlan.ENTERPRISE, "Enterprise",
                    "3000 studies/month, priority support", 3000, 30, 0)
    );

    private PlanCatalog() {}

    public static List<PlanDefinition> all() {
        return PLANS;
    }

    public static PlanDefinition of(CenterPlan plan) {
        return PLANS.stream().filter(p -> p.plan() == plan).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown plan: " + plan));
    }

    /** Position of the plan from lowest (0) to highest. */
    public static int rank(CenterPlan plan) {
        return Arrays.asList(CenterPlan.values()).indexOf(plan);
    }
}
