package com.webris.ris.enums;

/** How long a center's DICOM images are kept. One month is included in every plan. */
public enum StorageRetention {
    MONTH_1(1, "1 month"),
    MONTH_6(6, "6 months"),
    YEAR_1(12, "1 year"),
    YEAR_3(36, "3 years"),
    YEAR_5(60, "5 years");

    private final int months;
    private final String label;

    StorageRetention(int months, String label) {
        this.months = months;
        this.label = label;
    }

    public int months() {
        return months;
    }

    public String label() {
        return label;
    }
}
