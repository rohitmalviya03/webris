package com.webris.ris.enums;

public enum Role {
    SUPER_ADMIN,
    CENTER_ADMIN,
    RECEPTIONIST,
    TECHNICIAN,
    RADIOLOGIST,
    REPORT_APPROVER,
    /** Manages one branch: its patients, studies, bills, approvals and front-desk users. */
    BRANCH_ADMIN
}
