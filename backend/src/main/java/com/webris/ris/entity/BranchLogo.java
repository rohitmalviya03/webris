package com.webris.ris.entity;

import jakarta.persistence.*;
import lombok.*;

/** A branch's logo, kept in the database so it survives server rebuilds. */
@Entity
@Table(name = "branch_logos")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BranchLogo {

    @Id
    @Column(name = "branch_id")
    private Long branchId;

    @Lob
    @Column(name = "data", nullable = false, columnDefinition = "MEDIUMBLOB")
    private byte[] data;

    @Column(name = "content_type", nullable = false, length = 40)
    private String contentType;
}
