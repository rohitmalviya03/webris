package com.webris.ris.repository;

import com.webris.ris.entity.SubscriptionPlan;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SubscriptionPlanRepository extends JpaRepository<SubscriptionPlan, String> {

    @Query(value = "SELECT COUNT(*) FROM centers WHERE plan = :code", nativeQuery = true)
    long countCentersOnPlan(@Param("code") String code);

    @Query(value = "SELECT COUNT(*) FROM plan_upgrade_requests WHERE requested_plan = :code OR current_plan = :code", nativeQuery = true)
    long countRequestsWithPlan(@Param("code") String code);
}
