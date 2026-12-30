package com.webris.ris.entity;

import jakarta.persistence.*;
import lombok.*;

/** A radiologist's signature image, kept in the database so it survives server rebuilds. */
@Entity
@Table(name = "doctor_signatures")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DoctorSignature {

    @Id
    @Column(name = "doctor_id")
    private Long doctorId;

    @Lob
    @Column(name = "data", nullable = false, columnDefinition = "MEDIUMBLOB")
    private byte[] data;

    @Column(name = "content_type", nullable = false, length = 40)
    private String contentType;
}
