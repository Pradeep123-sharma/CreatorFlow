package com.autodm.repository;

import com.autodm.entity.DeliveryQuotaReservation;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface DeliveryQuotaReservationRepository
        extends JpaRepository<DeliveryQuotaReservation, Long> {

    @Modifying
    @Query(value = """
            INSERT IGNORE INTO delivery_quota_reservations
                (webhook_event_id, latest_delivery_id, user_id, usage_month, status)
            VALUES (:eventId, :deliveryId, :userId, :usageMonth, 'PENDING')
            """, nativeQuery = true)
    int insertPendingIfAbsent(
            @Param("eventId") Long webhookEventId,
            @Param("deliveryId") Long deliveryId,
            @Param("userId") Long userId,
            @Param("usageMonth") String usageMonth
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT r
            FROM DeliveryQuotaReservation r
            WHERE r.webhookEventId = :eventId
            """)
    Optional<DeliveryQuotaReservation> findByWebhookEventIdForUpdate(
            @Param("eventId") Long webhookEventId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT r
            FROM DeliveryQuotaReservation r
            WHERE r.latestDeliveryId = :deliveryId
            """)
    Optional<DeliveryQuotaReservation> findByLatestDeliveryIdForUpdate(
            @Param("deliveryId") Long deliveryId
    );

    Optional<DeliveryQuotaReservation> findByWebhookEventId(Long webhookEventId);

    @Modifying
    @Query("""
            DELETE FROM DeliveryQuotaReservation r
            WHERE r.webhookEventId = :eventId
              AND r.status = com.autodm.enums.QuotaReservationStatus.PENDING
            """)
    int deletePendingByWebhookEventId(@Param("eventId") Long webhookEventId);
}
