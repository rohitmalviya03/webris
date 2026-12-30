package com.webris.ris.repository;

import com.webris.ris.entity.PlanUpgradeRequest;
import com.webris.ris.enums.PlanRequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PlanUpgradeRequestRepository extends JpaRepository<PlanUpgradeRequest, Long> {

    List<PlanUpgradeRequest> findByCenterIdOrderByCreatedAtDesc(Long centerId);

    Optional<PlanUpgradeRequest> findFirstByCenterIdAndStatus(Long centerId, PlanRequestStatus status);

    @Query("SELECT r FROM PlanUpgradeRequest r JOIN FETCH r.center " +
           "WHERE (:status IS NULL OR r.status = :status) ORDER BY r.createdAt DESC")
    List<PlanUpgradeRequest> findAllWithCenter(@Param("status") PlanRequestStatus status);

    long countByStatus(PlanRequestStatus status);
}
