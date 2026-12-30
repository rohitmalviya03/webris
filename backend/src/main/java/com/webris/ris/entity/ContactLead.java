package com.webris.ris.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/** A quote / demo request sent from the public home page. */
@Entity
@Table(name = "contact_leads")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ContactLead {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "center_name", nullable = false, length = 200)
    private String centerName;

    @Column(length = 120)
    private String city;

    @Column(nullable = false, length = 20)
    private String phone;

    @Column(length = 160)
    private String email;

    /** Bucket chosen on the form, e.g. "300 – 1,000". */
    @Column(name = "cases_per_month", nullable = false, length = 40)
    private String casesPerMonth;

    @Column(length = 20)
    private String branches;

    /** Comma-separated modalities, e.g. "CT,MRI,X-ray". */
    @Column(length = 200)
    private String modalities;

    /** YES / NO / NOT_SURE */
    @Column(name = "needs_viewer", length = 20)
    private String needsViewer;

    @Column(length = 2000)
    private String message;

    /** RIS / LIMS / BOTH — which product the visitor asked about. */
    @Column(length = 20)
    private String product;

    /** Where the form was sent from, e.g. "ris.labnexa.in" or "labnexa.in". */
    @Column(length = 60)
    private String source;

    /** NEW / CONTACTED / CLOSED */
    @Column(nullable = false, length = 20)
    @Builder.Default
    private String status = "NEW";

    @Column(name = "admin_note", length = 1000)
    private String adminNote;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
