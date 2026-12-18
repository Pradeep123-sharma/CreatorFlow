package com.autodm.service;

import com.autodm.entity.DeliveryQuotaReservation;
import com.autodm.entity.MonthlyUserDmUsage;
import com.autodm.entity.User;
import com.autodm.enums.QuotaReservationOutcome;
import com.autodm.enums.QuotaReservationStatus;
import com.autodm.repository.DeliveryQuotaReservationRepository;
import com.autodm.repository.MonthlyUserDmUsageRepository;
import com.autodm.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UsageQuotaServiceTest {

    private static final Instant MONTH_BOUNDARY =
            Instant.parse("2026-12-31T18:30:00Z");

    private EntitlementService entitlementService;
    private MonthlyUserDmUsageRepository usageRepository;
    private DeliveryQuotaReservationRepository reservationRepository;
    private UserRepository userRepository;
    private UsageQuotaService quotaService;

    @BeforeEach
    void setUp() {
        entitlementService = mock(EntitlementService.class);
        usageRepository = mock(MonthlyUserDmUsageRepository.class);
        reservationRepository = mock(DeliveryQuotaReservationRepository.class);
        userRepository = mock(UserRepository.class);
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(new User()));
        quotaService = new UsageQuotaService(
                entitlementService,
                usageRepository,
                reservationRepository,
                userRepository,
                Clock.fixed(MONTH_BOUNDARY, ZoneOffset.UTC)
        );
        when(entitlementService.getNumericLimit(1L, "monthly_dm"))
                .thenReturn(EntitlementResult.available(2L));
    }

    @Test
    void shouldReserveUsingAsiaKolkataCalendarMonth() {
        DeliveryQuotaReservation reservation = reservation(100L, 200L, QuotaReservationStatus.PENDING);
        when(reservationRepository.findByWebhookEventIdForUpdate(100L))
                .thenReturn(Optional.empty(), Optional.of(reservation));
        when(usageRepository.reserveOne(1L, "2027-01", 2L)).thenReturn(1);

        assertEquals(
                QuotaReservationOutcome.RESERVED,
                quotaService.reserve(1L, 100L, 200L, "monthly_dm")
        );

        assertEquals(QuotaReservationStatus.RESERVED, reservation.getStatus());
        verify(usageRepository).ensureCounter(1L, "2027-01");
        verify(usageRepository).reserveOne(1L, "2027-01", 2L);
        InOrder lockOrder = inOrder(userRepository, reservationRepository);
        lockOrder.verify(userRepository).findByIdForUpdate(1L);
        lockOrder.verify(reservationRepository).findByWebhookEventIdForUpdate(100L);
    }

    @Test
    void shouldReturnExistingReservationForDeliveryRetriesWithoutIncrementingAgain() {
        DeliveryQuotaReservation reservation = reservation(100L, 200L, QuotaReservationStatus.RESERVED);
        when(reservationRepository.findByWebhookEventIdForUpdate(100L))
                .thenReturn(Optional.of(reservation));

        assertEquals(
                QuotaReservationOutcome.ALREADY_RESERVED,
                quotaService.reserve(1L, 100L, 201L, "monthly_dm")
        );

        assertEquals(201L, reservation.getLatestDeliveryId());
        verifyNoInteractions(usageRepository);
        verify(reservationRepository).saveAndFlush(reservation);
    }

    @Test
    void shouldReturnQuotaExhaustedAndRemoveUnneededReservation() {
        DeliveryQuotaReservation reservation = reservation(100L, 200L, QuotaReservationStatus.PENDING);
        when(reservationRepository.findByWebhookEventIdForUpdate(100L))
                .thenReturn(Optional.empty(), Optional.of(reservation));
        when(usageRepository.reserveOne(1L, "2027-01", 2L)).thenReturn(0);

        assertEquals(
                QuotaReservationOutcome.QUOTA_EXHAUSTED,
                quotaService.reserve(1L, 100L, 200L, "monthly_dm")
        );

        verify(reservationRepository).deletePendingByWebhookEventId(100L);
        assertEquals(QuotaReservationStatus.PENDING, reservation.getStatus());
    }

    @Test
    void shouldCommitOnceAndKeepUnknownReservationsCountedUntilReconciled() {
        DeliveryQuotaReservation reservation = reservation(100L, 200L, QuotaReservationStatus.RESERVED);
        when(reservationRepository.findByLatestDeliveryIdForUpdate(200L))
                .thenReturn(Optional.of(reservation));
        when(usageRepository.commitOne(1L, "2026-12")).thenReturn(1);

        assertEquals(QuotaReservationOutcome.UNKNOWN, quotaService.markUnknownForDelivery(200L));
        assertEquals(QuotaReservationStatus.UNKNOWN, reservation.getStatus());
        verify(usageRepository, never()).releaseOne(anyLong(), anyString());

        assertEquals(QuotaReservationOutcome.COMMITTED, quotaService.commitForDelivery(200L));
        assertEquals(QuotaReservationOutcome.ALREADY_COMMITTED, quotaService.commitForDelivery(200L));
        assertEquals(QuotaReservationStatus.COMMITTED, reservation.getStatus());
        verify(usageRepository, times(1)).commitOne(1L, "2026-12");
    }

    @Test
    void shouldReleaseOnlyAnUncommittedReservationAndBeIdempotent() {
        DeliveryQuotaReservation reservation = reservation(100L, 200L, QuotaReservationStatus.RESERVED);
        when(reservationRepository.findByWebhookEventIdForUpdate(100L))
                .thenReturn(Optional.of(reservation));
        when(usageRepository.releaseOne(1L, "2026-12")).thenReturn(1);

        assertEquals(QuotaReservationOutcome.RELEASED, quotaService.releaseForWebhookEvent(100L));
        assertEquals(QuotaReservationOutcome.ALREADY_RELEASED, quotaService.releaseForWebhookEvent(100L));
        assertEquals(QuotaReservationStatus.RELEASED, reservation.getStatus());
        verify(usageRepository, times(1)).releaseOne(1L, "2026-12");
    }

    @Test
    void shouldReturnExplicitMissingSubscriptionAndLimitOutcomes() {
        when(reservationRepository.findByWebhookEventIdForUpdate(100L))
                .thenReturn(Optional.empty());
        when(entitlementService.getNumericLimit(1L, "monthly_dm"))
                .thenReturn(EntitlementResult.unavailable(EntitlementResult.Status.NO_ACTIVE_SUBSCRIPTION));
        assertEquals(
                QuotaReservationOutcome.NO_ACTIVE_SUBSCRIPTION,
                quotaService.reserve(1L, 100L, 200L, "monthly_dm")
        );

        when(entitlementService.getNumericLimit(1L, "monthly_dm"))
                .thenReturn(EntitlementResult.unavailable(EntitlementResult.Status.MISSING_ENTITLEMENT));
        assertEquals(
                QuotaReservationOutcome.MISSING_LIMIT,
                quotaService.reserve(1L, 100L, 200L, "monthly_dm")
        );
        verifyNoInteractions(usageRepository);
        verify(reservationRepository, never()).insertPendingIfAbsent(anyLong(), anyLong(), anyLong(), anyString());
    }

    @Test
    void shouldRejectIncorrectOrNegativeLimitsWithoutCreatingReservations() {
        when(reservationRepository.findByWebhookEventIdForUpdate(100L))
                .thenReturn(Optional.empty());
        when(entitlementService.getNumericLimit(1L, "monthly_dm"))
                .thenReturn(EntitlementResult.unavailable(EntitlementResult.Status.TYPE_MISMATCH))
                .thenReturn(EntitlementResult.available(-1L));

        assertEquals(
                QuotaReservationOutcome.INVALID_LIMIT,
                quotaService.reserve(1L, 100L, 200L, "monthly_dm")
        );
        assertEquals(
                QuotaReservationOutcome.INVALID_LIMIT,
                quotaService.reserve(1L, 100L, 200L, "monthly_dm")
        );

        verifyNoInteractions(usageRepository);
        verify(reservationRepository, never()).insertPendingIfAbsent(anyLong(), anyLong(), anyLong(), anyString());
    }

    @Test
    void shouldReturnUsedReservedAndRemainingQuota() {
        MonthlyUserDmUsage usage = new MonthlyUserDmUsage();
        usage.setUsedCount(1L);
        usage.setReservedCount(1L);
        when(usageRepository.findByUserIdAndUsageMonth(1L, "2027-01"))
                .thenReturn(Optional.of(usage));

        EntitlementResult<QuotaSnapshot> result = quotaService.getUsage(1L, "monthly_dm");

        assertEquals(EntitlementResult.Status.AVAILABLE, result.status());
        assertEquals(new QuotaSnapshot("2027-01", 2L, 1L, 1L, 0L), result.value().orElseThrow());
    }

    private DeliveryQuotaReservation reservation(
            Long eventId,
            Long deliveryId,
            QuotaReservationStatus status
    ) {
        DeliveryQuotaReservation reservation = new DeliveryQuotaReservation();
        reservation.setWebhookEventId(eventId);
        reservation.setLatestDeliveryId(deliveryId);
        reservation.setUserId(1L);
        reservation.setUsageMonth("2026-12");
        reservation.setStatus(status);
        return reservation;
    }
}
