package com.webris.ris.enums;

public enum CenterPlan {
    /** No longer offered for new centers; kept so existing Trial centers still load. */
    TRIAL,
    STARTER,
    PROFESSIONAL,
    ENTERPRISE,
    /** Terms set per center by the super admin (for volumes above Enterprise). */
    CUSTOM
}
