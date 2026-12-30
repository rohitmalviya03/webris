package com.webris.ris.enums;

import java.time.LocalDateTime;

/**
 * How long a center's DICOM images are kept. 10 days are free on every plan; longer is charged per study.
 * YEAR_1 / YEAR_3 / YEAR_5 are older options, kept only so centers already on them still work.
 */
public enum StorageRetention {
    DAYS_10(10, 0, "10 days", true, true),
    MONTH_1(0, 1, "1 month", false, true),
    MONTH_3(0, 3, "3 months", false, true),
    MONTH_6(0, 6, "6 months", false, true),
    MONTH_12(0, 12, "12 months", false, true),
    MONTH_15(0, 15, "15 months", false, true),
    YEAR_1(0, 12, "1 year", false, false),
    YEAR_3(0, 36, "3 years", false, false),
    YEAR_5(0, 60, "5 years", false, false);

    private final int days;
    private final int months;
    private final String label;
    private final boolean free;
    private final boolean offered;

    StorageRetention(int days, int months, String label, boolean free, boolean offered) {
        this.days = days;
        this.months = months;
        this.label = label;
        this.free = free;
        this.offered = offered;
    }

    /** Whole months kept (0 for the 10-day option). */
    public int months() {
        return months;
    }

    public String label() {
        return label;
    }

    /** Included in every plan at no charge. */
    public boolean free() {
        return free;
    }

    /** Shown to centers and the super admin as a choice. */
    public boolean offered() {
        return offered;
    }

    /** Images of studies older than this can be removed. */
    public LocalDateTime cutoff(LocalDateTime now) {
        return days > 0 ? now.minusDays(days) : now.minusMonths(months);
    }

    public static final StorageRetention FREE = DAYS_10;
}
