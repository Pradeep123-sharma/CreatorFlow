package com.autodm.service;

import com.autodm.entity.User;
import com.autodm.repository.InstagramAccountRepository;
import com.autodm.repository.MonthlyDmUsageAlertRepository;
import com.autodm.repository.MonthlyDmUsageRepository;
import com.autodm.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MonthlyDmUsageAlertServiceTest {

    @Test
    void shouldSendAlertAt80And100PercentOncePerThresholdPerMonth() {
        var usageRepo = mock(MonthlyDmUsageRepository.class);
        var alertRepo = mock(MonthlyDmUsageAlertRepository.class);
        var userRepo = mock(UserRepository.class);
        var templates = new EmailTemplateService("https://app.autodm.test");
        var emailService = mock(TransactionalEmailService.class);

        when(userRepo.findById(7L)).thenReturn(Optional.of(User.builder().id(7L).email("u@example.com").build()));
        when(emailService.send(any())).thenReturn(true);

        var service = new MonthlyDmUsageAlertService(
                usageRepo, alertRepo, userRepo, templates, emailService, true, 100L
        );

        // 79/100 -> below 80%, no alert
        when(usageRepo.sumSentCountByUserIdAndUsageMonth(7L, "2026-12")).thenReturn(79L);
        service.checkAndSendThresholdAlerts(7L, "2026-12");
        verifyNoInteractions(emailService);

        // 80/100 -> sends 80% alert
        when(usageRepo.sumSentCountByUserIdAndUsageMonth(7L, "2026-12")).thenReturn(80L);
        when(alertRepo.existsByUserIdAndUsageMonthAndThresholdPercent(7L, "2026-12", 80)).thenReturn(false);
        when(alertRepo.claimThresholdAlert(7L, "2026-12", 80, 80L, 100L)).thenReturn(1);
        service.checkAndSendThresholdAlerts(7L, "2026-12");

        verify(emailService, times(1)).send(argThat(msg ->
                msg.subject().contains("80%") && "u@example.com".equals(msg.to())));

        // 90/100 -> already alerted for 80%, no duplicate email
        when(usageRepo.sumSentCountByUserIdAndUsageMonth(7L, "2026-12")).thenReturn(90L);
        when(alertRepo.existsByUserIdAndUsageMonthAndThresholdPercent(7L, "2026-12", 80)).thenReturn(true);
        service.checkAndSendThresholdAlerts(7L, "2026-12");
        verify(emailService, times(1)).send(any());

        // 100/100 -> sends 100% alert
        when(usageRepo.sumSentCountByUserIdAndUsageMonth(7L, "2026-12")).thenReturn(100L);
        when(alertRepo.existsByUserIdAndUsageMonthAndThresholdPercent(7L, "2026-12", 100)).thenReturn(false);
        when(alertRepo.claimThresholdAlert(7L, "2026-12", 100, 100L, 100L)).thenReturn(1);
        service.checkAndSendThresholdAlerts(7L, "2026-12");

        verify(emailService, times(1)).send(argThat(msg ->
                msg.subject().contains("100/100") && "u@example.com".equals(msg.to())));
    }

    @Test
    void shouldReleaseClaimIfEmailDeliveryFails() {
        var usageRepo = mock(MonthlyDmUsageRepository.class);
        var alertRepo = mock(MonthlyDmUsageAlertRepository.class);
        var userRepo = mock(UserRepository.class);
        var templates = new EmailTemplateService("");
        var emailService = mock(TransactionalEmailService.class);

        when(usageRepo.sumSentCountByUserIdAndUsageMonth(7L, "2026-12")).thenReturn(80L);
        when(alertRepo.existsByUserIdAndUsageMonthAndThresholdPercent(7L, "2026-12", 80)).thenReturn(false);
        when(userRepo.findById(7L)).thenReturn(Optional.of(User.builder().id(7L).email("u@example.com").build()));
        when(alertRepo.claimThresholdAlert(7L, "2026-12", 80, 80L, 100L)).thenReturn(1);
        when(emailService.send(any())).thenReturn(false);

        var service = new MonthlyDmUsageAlertService(
                usageRepo, alertRepo, userRepo, templates, emailService, true, 100L
        );
        service.checkAndSendThresholdAlerts(7L, "2026-12");

        verify(alertRepo).deleteClaim(7L, "2026-12", 80);
    }

    @Test
    void shouldTriggerUsageAlertCheckWhenIncrementingForDelivery() {
        var usageRepo = mock(MonthlyDmUsageRepository.class);
        var accountRepo = mock(InstagramAccountRepository.class);
        var alertService = mock(MonthlyDmUsageAlertService.class);
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-10T10:00:00Z"), ZoneOffset.UTC);

        when(usageRepo.findUserIdByDeliveryId(55L)).thenReturn(Optional.of(7L));

        var usageService = new MonthlyDmUsageService(usageRepo, accountRepo, alertService, fixedClock);
        usageService.incrementForDelivery(55L);

        verify(usageRepo).incrementForDelivery(55L, "2026-12");
        verify(alertService).checkAndSendThresholdAlerts(7L, "2026-12");
    }
}
