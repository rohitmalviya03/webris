package com.webris.ris.repository;

import com.webris.ris.entity.Branch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BranchRepository extends JpaRepository<Branch, Long> {

    List<Branch> findByCenterIdOrderByIsMainDescNameAsc(Long centerId);

    Optional<Branch> findFirstByCenterIdAndIsMainTrue(Long centerId);

    long countByCenterIdAndIsActiveTrue(Long centerId);
}
