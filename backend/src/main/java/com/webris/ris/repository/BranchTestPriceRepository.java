package com.webris.ris.repository;

import com.webris.ris.entity.BranchTestPrice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BranchTestPriceRepository extends JpaRepository<BranchTestPrice, Long> {

    List<BranchTestPrice> findByBranchId(Long branchId);

    Optional<BranchTestPrice> findByBranchIdAndTestId(Long branchId, Long testId);
}
