package com.webris.ris.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/** One email the system tried to send, so the super admin can see what went out and what failed. */
@Entity
@Table(name = "email_log", indexes = @Index(name = "idx_email_center", columnList = "center_id"))
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmailLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "center_id")
    private Long centerId;

    @Column(name = "email_type", length = 40, nullable = false)
    private String type;

    @Column(name = "to_address", length = 500, nullable = false)
    private String to;

    @Column(length = 300, nullable = false)
    private String subject;

    /** SENT, FAILED or SKIPPED (email not set up) */
    @Column(length = 20, nullable = false)
    private String status;

    @Column(length = 500)
    private String error;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
