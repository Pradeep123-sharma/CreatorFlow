package com.autodm.repository;

import com.autodm.entity.SubscriptionPlan;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SubscriptionPlanRepository extends JpaRepository<SubscriptionPlan, Long> {

    List<SubscriptionPlan> findAllByOrderByNameAsc();

    List<SubscriptionPlan> findAllByPublishedTrueOrderByPriceMinorAscIdAsc();

    List<SubscriptionPlan> findAllByPublishedTrueAndActiveTrueOrderByPriceMinorAscIdAsc();

    Optional<SubscriptionPlan> findByCode(String code);

    boolean existsByCode(String code);

    boolean existsByCodeAndIdNot(String code, Long id);

    boolean existsByName(String name);

    boolean existsByNameAndIdNot(String name, Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM SubscriptionPlan p WHERE p.id = :id")
    Optional<SubscriptionPlan> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("SELECT p FROM SubscriptionPlan p WHERE p.id = :id AND p.published = true")
    Optional<SubscriptionPlan> findByIdAndPublishedTrue(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("SELECT p FROM SubscriptionPlan p WHERE p.defaultPlan = true AND p.published = true")
    Optional<SubscriptionPlan> findByDefaultPlanTrueAndPublishedTrue();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM SubscriptionPlan p WHERE p.defaultPlan = true")
    Optional<SubscriptionPlan> findByDefaultPlanTrueForUpdate();

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE SubscriptionPlan p SET p.defaultPlan = false WHERE p.defaultPlan = true")
    int clearDefaultPlan();
}
