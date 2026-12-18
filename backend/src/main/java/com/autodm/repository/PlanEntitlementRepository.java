package com.autodm.repository;

import com.autodm.entity.PlanEntitlement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PlanEntitlementRepository extends JpaRepository<PlanEntitlement, Long> {

    List<PlanEntitlement> findAllByPlan_IdOrderByEntitlementKeyAsc(Long planId);

    List<PlanEntitlement> findAllByPlan_IdInOrderByPlan_IdAscEntitlementKeyAsc(List<Long> planIds);

    Optional<PlanEntitlement> findByPlan_IdAndEntitlementKey(Long planId, String entitlementKey);

    @Modifying
    @Query("DELETE FROM PlanEntitlement e WHERE e.plan.id = :planId")
    int deleteAllByPlanId(@Param("planId") Long planId);
}
