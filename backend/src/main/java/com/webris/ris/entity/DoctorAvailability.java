package com.webris.ris.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalTime;

/**
 * One weekly reporting slot of a radiologist, e.g. Monday 09:00–13:00.
 * A slot whose end is at or before its start runs past midnight (e.g. 22:00–06:00).
 */
@Entity
@Table(name = "doctor_availability", indexes = @Index(name = "idx_avail_doctor", columnList = "doctor_id"))
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DoctorAvailability {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "doctor_id", nullable = false)
    private Long doctorId;

    @Column(name = "center_id", nullable = false)
    private Long centerId;

    /** 1 = Monday … 7 = Sunday */
    @Column(name = "day_of_week", nullable = false)
    private Integer dayOfWeek;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;
}
