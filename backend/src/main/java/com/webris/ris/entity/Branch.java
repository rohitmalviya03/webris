package com.webris.ris.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/** A location of a center. Every center has one main branch; more are paid add-ons. */
@Entity
@Table(name = "branches")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Branch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "center_id", nullable = false)
    private Long centerId;

    @Column(nullable = false)
    private String name;

    private String address;
    private String phone;

    @Column(name = "is_main")
    @Builder.Default
    private Boolean isMain = false;

    @Column(name = "is_active")
    @Builder.Default
    private Boolean isActive = true;

    // ── Report header (letterhead) for this branch ──
    /** Big name on reports and bills; empty = the center's name */
    @Column(name = "header_title", length = 150)
    private String headerTitle;

    @Column(name = "header_tagline", length = 200)
    private String headerTagline;

    @Column(name = "header_email", length = 150)
    private String headerEmail;

    @Column(name = "header_website", length = 150)
    private String headerWebsite;

    /** Registration / accreditation line, e.g. "Reg. No. 1234 | AERB licensed" */
    @Column(name = "header_registration", length = 250)
    private String headerRegistration;

    /** Small print at the bottom of each report */
    @Column(name = "report_footer", length = 600)
    private String reportFooter;

    /** SYSTEM = print our header; PREPRINTED = leave blank space for pre-printed letterhead paper */
    @Column(name = "letterhead_mode", length = 20)
    private String letterheadMode;

    @Column(name = "header_space_mm")
    private Integer headerSpaceMm;

    @Column(name = "footer_space_mm")
    private Integer footerSpaceMm;

    /** Changes each time the logo changes; null = no logo */
    @Column(name = "logo_version")
    private Long logoVersion;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
