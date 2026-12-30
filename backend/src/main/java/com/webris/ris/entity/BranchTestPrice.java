package com.webris.ris.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

/** A branch's own price for a catalog test; when absent the catalog price applies. */
@Entity
@Table(name = "branch_test_prices",
       uniqueConstraints = @UniqueConstraint(columnNames = {"branch_id", "test_id"}))
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BranchTestPrice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @Column(name = "test_id", nullable = false)
    private Long testId;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price;
}
