package com.webris.ris.enums;

import java.time.LocalDateTime;

/**
 * How long a center's DICOM images are kept. 10 days are free on every plan; 1 month, 3 months, 6 months,
 * 1, 3 and 5 years are charged per study.
 */
public enum StorageRetention {
    DAYS_10(10, 0, "10 days", true, true),
    MONTH_1(0, 1, "1 month", false, true),
    MONTH_3(0, 3, "3 months", false, true),
    MONTH_6(0, 6, "6 months", false, true),
    YEAR_1(0, 12, "1 year", false, true),
    YEAR_3(0, 36, "3 years", false, true),
    YEAR_5(0, 60, "5 years", false, true),
    /** Not offered (briefly listed); kept so a saved value still loads. */
    MONTH_12(0, 12, "12 months", false, false),
    MONTH_15(0, 15, "15 months", false, false);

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
