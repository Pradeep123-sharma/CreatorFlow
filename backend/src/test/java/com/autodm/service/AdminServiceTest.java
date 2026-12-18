package com.autodm.service;

import com.autodm.dto.AdminOverviewResponse;
import com.autodm.dto.AdminUserResponse;
import com.autodm.entity.*;
import com.autodm.enums.MessageDeliveryStatus;
import com.autodm.enums.WebhookEventStatus;
import com.autodm.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AdminServiceTest {

    private UserRepository userRepository;
    private InstagramAccountRepository accountRepository;
    private AutomationRuleRepository ruleRepository;
    private MessageDeliveryRepository deliveryRepository;
    private InstagramWebhookEventRepository webhookEventRepository;
    private MonthlyDmUsageRepository monthlyDmUsageRepository;
    private MetaComplianceRequestRepository complianceRequestRepository;
    private AuthActionTokenRepository authActionTokenRepository;
    private AdminAuditLogRepository auditLogRepository;
    private Clock clock;
    private AdminService adminService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        accountRepository = mock(InstagramAccountRepository.class);
        ruleRepository = mock(AutomationRuleRepository.class);
        deliveryRepository = mock(MessageDeliveryRepository.class);
        webhookEventRepository = mock(InstagramWebhookEventRepository.class);
        monthlyDmUsageRepository = mock(MonthlyDmUsageRepository.class);
        complianceRequestRepository = mock(MetaComplianceRequestRepository.class);
        authActionTokenRepository = mock(AuthActionTokenRepository.class);
        auditLogRepository = mock(AdminAuditLogRepository.class);
        clock = Clock.fixed(Instant.parse("2026-12-15T10:30:00Z"), ZoneOffset.UTC);

        adminService = new AdminService(
                userRepository,
                accountRepository,
                ruleRepository,
                deliveryRepository,
                webhookEventRepository,
                monthlyDmUsageRepository,
                complianceRequestRepository,
                authActionTokenRepository,
                auditLogRepository,
                clock
        );
    }

    @Test
    void shouldAggregateOverviewMetrics() {
        when(userRepository.count()).thenReturn(25L);
        when(userRepository.countByEmailVerifiedTrue()).thenReturn(20L);
        when(userRepository.countBySuspendedTrue()).thenReturn(2L);
        when(userRepository.countByRole(UserRole.ADMIN)).thenReturn(3L);
        when(accountRepository.count()).thenReturn(15L);
        when(accountRepository.countByTokenExpiresAtIsNotNullAndTokenExpiresAtBefore(any())).thenReturn(2L);
        when(accountRepository.countByTokenRefreshErrorIsNotNull()).thenReturn(1L);
        when(ruleRepository.count()).thenReturn(40L);
        when(ruleRepository.countByActiveTrue()).thenReturn(32L);
        when(monthlyDmUsageRepository.sumSentCountByUsageMonth("2026-12")).thenReturn(512L);
        when(complianceRequestRepository.count()).thenReturn(4L);

        var sentDeliveryCount = mock(MessageDeliveryRepository.StatusCountProjection.class);
        when(sentDeliveryCount.getStatus()).thenReturn(MessageDeliveryStatus.SENT);
        when(sentDeliveryCount.getTotal()).thenReturn(300L);
        when(deliveryRepository.countGroupedByStatus()).thenReturn(List.of(sentDeliveryCount));

        var failedWebhookCount = mock(InstagramWebhookEventRepository.StatusCountProjection.class);
        when(failedWebhookCount.getStatus()).thenReturn(WebhookEventStatus.FAILED);
        when(failedWebhookCount.getTotal()).thenReturn(3L);
        when(webhookEventRepository.countGroupedByStatus()).thenReturn(List.of(failedWebhookCount));

        AdminOverviewResponse overview = adminService.getOverview();
        assertEquals(25L, overview.totalUsers());
        assertEquals(20L, overview.verifiedUsers());
        assertEquals(2L, overview.suspendedUsers());
        assertEquals(3L, overview.adminUsers());
        assertEquals(512L, overview.currentMonthSentDms());
        assertEquals(300L, overview.deliveriesByStatus().get("SENT"));
        assertEquals(3L, overview.webhooksByStatus().get("FAILED"));
    }

    @Test
    void shouldProtectAgainstSelfDemotionLastAdminAndLogRoleChanges() {
        User admin = User.builder().id(1L).email("admin@example.com").role(UserRole.ADMIN).build();
        User target = User.builder().id(2L).email("user@example.com").role(UserRole.USER).emailVerified(true).build();
        User otherAdmin = User.builder().id(3L).email("admin2@example.com").role(UserRole.ADMIN).build();

        when(userRepository.findByEmail("admin@example.com")).thenReturn(Optional.of(admin));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(userRepository.findById(2L)).thenReturn(Optional.of(target));
        when(userRepository.findById(3L)).thenReturn(Optional.of(otherAdmin));

        ResponseStatusException selfEx = assertThrows(ResponseStatusException.class,
                () -> adminService.updateUserRole(1L, UserRole.USER, "admin@example.com"));
        assertEquals(HttpStatus.BAD_REQUEST, selfEx.getStatusCode());

        when(userRepository.countByRoleAndSuspendedFalse(UserRole.ADMIN)).thenReturn(1L);
        ResponseStatusException lastAdminEx = assertThrows(ResponseStatusException.class,
                () -> adminService.updateUserRole(3L, UserRole.USER, "admin@example.com"));
        assertEquals(HttpStatus.CONFLICT, lastAdminEx.getStatusCode());

        AdminUserResponse promoted = adminService.updateUserRole(2L, UserRole.ADMIN, "admin@example.com");
        assertEquals("ADMIN", promoted.role());
        verify(auditLogRepository).save(argThat(log ->
                "UPDATE_USER_ROLE".equals(log.getAction()) && "2".equals(log.getTargetId())));
    }

    @Test
    void shouldSuspendVerifyAndRetryWebhookWithAuditTrail() {
        User admin = User.builder().id(1L).email("admin@example.com").role(UserRole.ADMIN).build();
        User target = User.builder().id(2L).email("creator@example.com").role(UserRole.USER).emailVerified(false).build();

        when(userRepository.findByEmail("admin@example.com")).thenReturn(Optional.of(admin));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(userRepository.findById(2L)).thenReturn(Optional.of(target));

        ResponseStatusException selfSuspendEx = assertThrows(ResponseStatusException.class,
                () -> adminService.updateUserSuspension(1L, true, "test", "admin@example.com"));
        assertEquals(HttpStatus.BAD_REQUEST, selfSuspendEx.getStatusCode());

        AdminUserResponse suspended = adminService.updateUserSuspension(2L, true, "Spam abuse", "admin@example.com");
        assertTrue(suspended.suspended());
        assertEquals("Spam abuse", suspended.suspendedReason());

        AdminUserResponse verified = adminService.verifyUserEmail(2L, "admin@example.com");
        assertTrue(verified.emailVerified());
        verify(authActionTokenRepository).invalidateActiveTokens(eq(2L), eq(AuthActionTokenType.EMAIL_VERIFICATION), any());

        InstagramWebhookEvent failedEvent = InstagramWebhookEvent.builder()
                .id(77L)
                .commentId("c_77")
                .status(WebhookEventStatus.FAILED)
                .build();
        when(webhookEventRepository.findById(77L)).thenReturn(Optional.of(failedEvent));
        when(webhookEventRepository.requeueFailedEvent(eq(77L), any())).thenReturn(1);

        adminService.retryFailedWebhookEvent(77L, "admin@example.com");
        verify(auditLogRepository, times(3)).save(any(AdminAuditLog.class));
    }

    @Test
    void shouldRequireAnActiveDatabaseAdmin() {
        User regularUser = User.builder()
                .id(4L)
                .email("creator@example.com")
                .role(UserRole.USER)
                .build();
        User suspendedAdmin = User.builder()
                .id(5L)
                .email("suspended-admin@example.com")
                .role(UserRole.ADMIN)
                .suspended(true)
                .build();
        when(userRepository.findByEmail("creator@example.com")).thenReturn(Optional.of(regularUser));
        when(userRepository.findByEmail("suspended-admin@example.com")).thenReturn(Optional.of(suspendedAdmin));

        ResponseStatusException nonAdmin = assertThrows(ResponseStatusException.class,
                () -> adminService.verifyActiveAdmin("creator@example.com"));
        ResponseStatusException suspended = assertThrows(ResponseStatusException.class,
                () -> adminService.verifyActiveAdmin("suspended-admin@example.com"));

        assertEquals(HttpStatus.FORBIDDEN, nonAdmin.getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN, suspended.getStatusCode());
    }

    @Test
    void shouldRecordSubscriptionPlanChangesInTheExistingAuditLog() {
        User admin = User.builder()
                .id(8L)
                .email("admin@example.com")
                .role(UserRole.ADMIN)
                .build();
        when(userRepository.findByEmail("admin@example.com")).thenReturn(Optional.of(admin));

        adminService.recordSubscriptionPlanAudit(
                "ADMIN@example.com",
                "PUBLISH_SUBSCRIPTION_PLAN",
                17L,
                "Published plan Example"
        );

        verify(auditLogRepository).save(argThat(log ->
                log.getAdminUserId().equals(8L)
                        && "admin@example.com".equals(log.getAdminEmail())
                        && "PUBLISH_SUBSCRIPTION_PLAN".equals(log.getAction())
                        && "SUBSCRIPTION_PLAN".equals(log.getTargetType())
                        && "17".equals(log.getTargetId())
                        && "Published plan Example".equals(log.getDetails())
        ));
    }
}
