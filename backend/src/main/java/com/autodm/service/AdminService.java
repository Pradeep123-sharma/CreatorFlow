package com.autodm.service;

import com.autodm.dto.*;
import com.autodm.entity.*;
import com.autodm.enums.MessageDeliveryStatus;
import com.autodm.enums.WebhookEventStatus;
import com.autodm.repository.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
public class AdminService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final Duration EXPIRING_SOON_WINDOW = Duration.ofDays(7);

    private final UserRepository userRepository;
    private final InstagramAccountRepository accountRepository;
    private final AutomationRuleRepository ruleRepository;
    private final MessageDeliveryRepository deliveryRepository;
    private final InstagramWebhookEventRepository webhookEventRepository;
    private final MonthlyDmUsageRepository monthlyDmUsageRepository;
    private final MetaComplianceRequestRepository complianceRequestRepository;
    private final AuthActionTokenRepository authActionTokenRepository;
    private final AdminAuditLogRepository auditLogRepository;
    private final Clock clock;

    @Autowired
    public AdminService(
            UserRepository userRepository,
            InstagramAccountRepository accountRepository,
            AutomationRuleRepository ruleRepository,
            MessageDeliveryRepository deliveryRepository,
            InstagramWebhookEventRepository webhookEventRepository,
            MonthlyDmUsageRepository monthlyDmUsageRepository,
            MetaComplianceRequestRepository complianceRequestRepository,
            AuthActionTokenRepository authActionTokenRepository,
            AdminAuditLogRepository auditLogRepository
    ) {
        this(
                userRepository,
                accountRepository,
                ruleRepository,
                deliveryRepository,
                webhookEventRepository,
                monthlyDmUsageRepository,
                complianceRequestRepository,
                authActionTokenRepository,
                auditLogRepository,
                Clock.system(ZoneId.of("Asia/Kolkata"))
        );
    }

    AdminService(
            UserRepository userRepository,
            InstagramAccountRepository accountRepository,
            AutomationRuleRepository ruleRepository,
            MessageDeliveryRepository deliveryRepository,
            InstagramWebhookEventRepository webhookEventRepository,
            MonthlyDmUsageRepository monthlyDmUsageRepository,
            MetaComplianceRequestRepository complianceRequestRepository,
            AuthActionTokenRepository authActionTokenRepository,
            AdminAuditLogRepository auditLogRepository,
            Clock clock
    ) {
        this.userRepository = userRepository;
        this.accountRepository = accountRepository;
        this.ruleRepository = ruleRepository;
        this.deliveryRepository = deliveryRepository;
        this.webhookEventRepository = webhookEventRepository;
        this.monthlyDmUsageRepository = monthlyDmUsageRepository;
        this.complianceRequestRepository = complianceRequestRepository;
        this.authActionTokenRepository = authActionTokenRepository;
        this.auditLogRepository = auditLogRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AdminOverviewResponse getOverview() {
        Instant now = clock.instant();
        Instant expiringCutoff = now.plus(EXPIRING_SOON_WINDOW);
        String currentMonth = YearMonth.now(clock).toString();

        Map<String, Long> deliveriesByStatus = new LinkedHashMap<>();
        for (MessageDeliveryStatus status : MessageDeliveryStatus.values()) {
            deliveriesByStatus.put(status.name(), 0L);
        }
        for (var row : deliveryRepository.countGroupedByStatus()) {
            if (row.getStatus() != null) {
                deliveriesByStatus.put(row.getStatus().name(), row.getTotal());
            }
        }

        Map<String, Long> webhooksByStatus = new LinkedHashMap<>();
        for (WebhookEventStatus status : WebhookEventStatus.values()) {
            webhooksByStatus.put(status.name(), 0L);
        }
        for (var row : webhookEventRepository.countGroupedByStatus()) {
            if (row.getStatus() != null) {
                webhooksByStatus.put(row.getStatus().name(), row.getTotal());
            }
        }

        return new AdminOverviewResponse(
                userRepository.count(),
                userRepository.countByEmailVerifiedTrue(),
                userRepository.countBySuspendedTrue(),
                userRepository.countByRole(UserRole.ADMIN),
                accountRepository.count(),
                accountRepository.countByTokenExpiresAtIsNotNullAndTokenExpiresAtBefore(expiringCutoff),
                accountRepository.countByTokenRefreshErrorIsNotNull(),
                ruleRepository.count(),
                ruleRepository.countByActiveTrue(),
                monthlyDmUsageRepository.sumSentCountByUsageMonth(currentMonth),
                currentMonth,
                complianceRequestRepository.count(),
                deliveriesByStatus,
                webhooksByStatus
        );
    }

    @Transactional(readOnly = true)
    public AdminPageResponse<AdminUserResponse> listUsers(
            String search,
            UserRole role,
            Boolean verified,
            Boolean suspended,
            int page,
            int size
    ) {
        Pageable pageable = pageRequest(page, size);
        String normalizedSearch = normalizeSearch(search);
        Page<User> result = userRepository.findAdminUsers(normalizedSearch, role, verified, suspended, pageable);

        List<Long> userIds = result.getContent().stream().map(User::getId).toList();
        Map<Long, Long> accountCounts = new HashMap<>();
        Map<Long, Long> monthlyUsage = new HashMap<>();
        if (!userIds.isEmpty()) {
            String currentMonth = YearMonth.now(clock).toString();
            for (var row : accountRepository.countAccountsByUserIds(userIds)) {
                accountCounts.put(row.getUserId(), row.getTotal());
            }
            for (var row : monthlyDmUsageRepository.sumSentCountByUserIdsAndUsageMonth(userIds, currentMonth)) {
                monthlyUsage.put(row.getUserId(), row.getTotalSent());
            }
        }

        List<AdminUserResponse> content = result.getContent().stream()
                .map(user -> toUserResponse(
                        user,
                        accountCounts.getOrDefault(user.getId(), 0L),
                        monthlyUsage.getOrDefault(user.getId(), 0L)
                ))
                .toList();

        return toPageResponse(result, content);
    }

    @Transactional
    public AdminUserResponse updateUserRole(Long userId, UserRole newRole, String adminEmail) {
        if (newRole == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Role is required");
        }
        User admin = requireAdminActor(adminEmail);
        User target = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        if (Objects.equals(admin.getId(), target.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You cannot change your own role");
        }

        UserRole currentRole = target.getRole() != null ? target.getRole() : UserRole.USER;
        if (currentRole == UserRole.ADMIN && newRole != UserRole.ADMIN && !target.isSuspended()) {
            long activeAdmins = userRepository.countByRoleAndSuspendedFalse(UserRole.ADMIN);
            if (activeAdmins <= 1) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot demote the last active admin");
            }
        }

        target.setRole(newRole);
        target.revokeSessions();
        userRepository.save(target);

        recordAudit(
                admin,
                "UPDATE_USER_ROLE",
                "USER",
                String.valueOf(target.getId()),
                "Changed role for " + target.getEmail() + " from " + currentRole + " to " + newRole
        );

        return buildSingleUserResponse(target);
    }

    @Transactional
    public AdminUserResponse updateUserSuspension(
            Long userId,
            boolean suspended,
            String reason,
            String adminEmail
    ) {
        User admin = requireAdminActor(adminEmail);
        User target = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        if (Objects.equals(admin.getId(), target.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You cannot suspend your own account");
        }

        if (suspended && target.getRole() == UserRole.ADMIN && !target.isSuspended()) {
            long activeAdmins = userRepository.countByRoleAndSuspendedFalse(UserRole.ADMIN);
            if (activeAdmins <= 1) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot suspend the last active admin");
            }
        }

        Instant now = clock.instant();
        String trimmedReason = (reason == null || reason.isBlank()) ? null : reason.strip();
        target.setSuspended(suspended);
        target.revokeSessions();
        target.setSuspendedAt(suspended ? now : null);
        target.setSuspendedReason(suspended ? trimmedReason : null);
        userRepository.save(target);

        recordAudit(
                admin,
                suspended ? "SUSPEND_USER" : "UNSUSPEND_USER",
                "USER",
                String.valueOf(target.getId()),
                (suspended ? "Suspended " : "Unsuspended ") + target.getEmail()
                        + (suspended && trimmedReason != null ? " (" + trimmedReason + ")" : "")
        );

        return buildSingleUserResponse(target);
    }

    @Transactional
    public AdminUserResponse verifyUserEmail(Long userId, String adminEmail) {
        User admin = requireAdminActor(adminEmail);
        User target = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        if (!target.isEmailVerified()) {
            Instant now = clock.instant();
            target.setEmailVerified(true);
            target.setEmailVerifiedAt(now);
            userRepository.save(target);
            authActionTokenRepository.invalidateActiveTokens(
                    target.getId(),
                    AuthActionTokenType.EMAIL_VERIFICATION,
                    now
            );

            recordAudit(
                    admin,
                    "VERIFY_USER_EMAIL",
                    "USER",
                    String.valueOf(target.getId()),
                    "Manually verified email for " + target.getEmail()
            );
        }

        return buildSingleUserResponse(target);
    }

    @Transactional(readOnly = true)
    public AdminPageResponse<AdminInstagramAccountResponse> listInstagramAccounts(
            String search,
            String health,
            int page,
            int size
    ) {
        Pageable pageable = pageRequest(page, size);
        String normalizedSearch = normalizeSearch(search);
        String normalizedHealth = normalizeHealthFilter(health);
        Instant now = clock.instant();
        Instant expiringBefore = now.plus(EXPIRING_SOON_WINDOW);

        Page<InstagramAccount> result = accountRepository.findAdminAccounts(
                normalizedSearch,
                normalizedHealth,
                expiringBefore,
                pageable
        );

        List<AdminInstagramAccountResponse> content = result.getContent().stream()
                .map(acc -> new AdminInstagramAccountResponse(
                        acc.getId(),
                        acc.getUser() != null ? acc.getUser().getId() : null,
                        acc.getUser() != null ? acc.getUser().getEmail() : null,
                        acc.getIgUserId(),
                        acc.getUsername(),
                        acc.getTokenExpiresAt(),
                        acc.getTokenExpiresAt() != null && !acc.getTokenExpiresAt().isAfter(now),
                        acc.getTokenRefreshAttemptedAt(),
                        acc.getTokenRefreshError(),
                        acc.getCreatedAt()
                ))
                .toList();

        return toPageResponse(result, content);
    }

    @Transactional(readOnly = true)
    public AdminPageResponse<AdminDeliveryResponse> listDeliveries(
            MessageDeliveryStatus status,
            String search,
            int page,
            int size
    ) {
        Pageable pageable = pageRequest(page, size);
        Page<MessageDelivery> result = deliveryRepository.findAdminDeliveries(
                status,
                normalizeSearch(search),
                pageable
        );

        List<AdminDeliveryResponse> content = result.getContent().stream()
                .map(d -> new AdminDeliveryResponse(
                        d.getId(),
                        d.getUser() != null ? d.getUser().getId() : null,
                        d.getUser() != null ? d.getUser().getEmail() : null,
                        d.getIgAccountId(),
                        d.getInstagramAccount() != null ? d.getInstagramAccount().getUsername() : null,
                        d.getAutomationRule() != null ? d.getAutomationRule().getName() : null,
                        d.getCommentId(),
                        d.getWebhookEvent() != null ? d.getWebhookEvent().getCommenterUsername() : null,
                        d.getStatus().name(),
                        d.getAttemptCount(),
                        d.getErrorCode(),
                        d.getSentAt(),
                        d.getCreatedAt()
                ))
                .toList();

        return toPageResponse(result, content);
    }

    @Transactional(readOnly = true)
    public AdminPageResponse<AdminWebhookEventResponse> listWebhookEvents(
            WebhookEventStatus status,
            String search,
            int page,
            int size
    ) {
        Pageable pageable = pageRequest(page, size);
        Page<InstagramWebhookEvent> result = webhookEventRepository.findAdminEvents(
                status,
                normalizeSearch(search),
                pageable
        );

        List<AdminWebhookEventResponse> content = result.getContent().stream()
                .map(e -> new AdminWebhookEventResponse(
                        e.getId(),
                        e.getUser() != null ? e.getUser().getId() : null,
                        e.getUser() != null ? e.getUser().getEmail() : null,
                        e.getIgAccountId(),
                        e.getInstagramAccount() != null ? e.getInstagramAccount().getUsername() : null,
                        e.getCommentId(),
                        e.getCommenterUsername(),
                        e.getCommentText(),
                        e.getMediaId(),
                        e.getStatus().name(),
                        e.getRetryCount(),
                        e.getLastErrorCode(),
                        e.getNextAttemptAt(),
                        e.getProcessedAt(),
                        e.getCreatedAt()
                ))
                .toList();

        return toPageResponse(result, content);
    }

    @Transactional
    public void retryFailedWebhookEvent(Long eventId, String adminEmail) {
        User admin = requireAdminActor(adminEmail);
        InstagramWebhookEvent event = webhookEventRepository.findById(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Webhook event not found"));

        if (event.getStatus() != WebhookEventStatus.FAILED) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Only FAILED webhook events can be retried"
            );
        }

        int updated = webhookEventRepository.requeueFailedEvent(eventId, clock.instant());
        if (updated == 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Webhook event state changed before retry could be queued"
            );
        }

        recordAudit(
                admin,
                "RETRY_WEBHOOK_EVENT",
                "WEBHOOK_EVENT",
                String.valueOf(eventId),
                "Re-queued failed webhook event for commentId=" + event.getCommentId()
        );
    }

    @Transactional(readOnly = true)
    public AdminPageResponse<AdminComplianceRequestResponse> listComplianceRequests(
            String requestType,
            int page,
            int size
    ) {
        Pageable pageable = pageRequest(page, size);
        String normalizedType = normalizeComplianceType(requestType);
        Page<MetaComplianceRequest> result = complianceRequestRepository.findAdminRequests(normalizedType, pageable);

        List<AdminComplianceRequestResponse> content = result.getContent().stream()
                .map(r -> new AdminComplianceRequestResponse(
                        r.getId(),
                        r.getRequestType(),
                        r.getMetaUserId(),
                        r.getConfirmationCode(),
                        r.getStatus(),
                        r.getAccountsAffected(),
                        r.getDetails(),
                        r.getRequestedAt(),
                        r.getCompletedAt()
                ))
                .toList();

        return toPageResponse(result, content);
    }

    @Transactional(readOnly = true)
    public AdminPageResponse<AdminAuditLogResponse> listAuditLogs(int page, int size) {
        Pageable pageable = pageRequest(page, size);
        Page<AdminAuditLog> result = auditLogRepository.findAllByOrderByCreatedAtDescIdDesc(pageable);

        List<AdminAuditLogResponse> content = result.getContent().stream()
                .map(a -> new AdminAuditLogResponse(
                        a.getId(),
                        a.getAdminUserId(),
                        a.getAdminEmail(),
                        a.getAction(),
                        a.getTargetType(),
                        a.getTargetId(),
                        a.getDetails(),
                        a.getCreatedAt()
                ))
                .toList();

        return toPageResponse(result, content);
    }

    @Transactional(readOnly = true)
    public void verifyActiveAdmin(String adminEmail) {
        requireAdminActor(adminEmail);
    }

    @Transactional
    public void recordSubscriptionPlanAudit(
            String adminEmail,
            String action,
            Long planId,
            String details
    ) {
        User admin = requireAdminActor(adminEmail);
        recordAudit(admin, action, "SUBSCRIPTION_PLAN", String.valueOf(planId), details);
    }

    private User requireAdminActor(String adminEmail) {
        String normalized = adminEmail == null ? "" : adminEmail.trim().toLowerCase(Locale.ROOT);
        User admin = userRepository.findByEmail(normalized)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Admin user not found"));
        if (admin.getRole() != UserRole.ADMIN || admin.isSuspended()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Active admin access required");
        }
        return admin;
    }

    private AdminUserResponse buildSingleUserResponse(User user) {
        long accounts = accountRepository.countByUserId(user.getId());
        String currentMonth = YearMonth.now(clock).toString();
        long sentThisMonth = monthlyDmUsageRepository.sumSentCountByUserIdAndUsageMonth(user.getId(), currentMonth);
        return toUserResponse(user, accounts, sentThisMonth);
    }

    private AdminUserResponse toUserResponse(User user, long connectedAccountsCount, long monthlyDmSentCount) {
        UserRole role = user.getRole() != null ? user.getRole() : UserRole.USER;
        return new AdminUserResponse(
                user.getId(),
                user.getEmail(),
                role.name(),
                user.isEmailVerified(),
                user.getEmailVerifiedAt(),
                user.isSuspended(),
                user.getSuspendedAt(),
                user.getSuspendedReason(),
                connectedAccountsCount,
                monthlyDmSentCount,
                user.getCreatedAt()
        );
    }

    private void recordAudit(
            User admin,
            String action,
            String targetType,
            String targetId,
            String details
    ) {
        String safeDetails = details != null && details.length() > 500
                ? details.substring(0, 500)
                : details;
        auditLogRepository.save(AdminAuditLog.builder()
                .adminUserId(admin.getId())
                .adminEmail(admin.getEmail())
                .action(action)
                .targetType(targetType)
                .targetId(targetId)
                .details(safeDetails)
                .createdAt(clock.instant())
                .build());
    }

    private static Pageable pageRequest(int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = size <= 0 ? DEFAULT_PAGE_SIZE : Math.min(MAX_PAGE_SIZE, size);
        return PageRequest.of(safePage, safeSize);
    }

    private static <T> AdminPageResponse<T> toPageResponse(Page<?> page, List<T> content) {
        return new AdminPageResponse<>(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    private static String normalizeSearch(String search) {
        if (search == null || search.isBlank()) {
            return null;
        }
        String trimmed = search.strip();
        return trimmed.length() > 100 ? trimmed.substring(0, 100) : trimmed;
    }

    private static String normalizeHealthFilter(String health) {
        if (health == null || health.isBlank()) {
            return "ALL";
        }
        String upper = health.strip().toUpperCase(Locale.ROOT);
        if ("EXPIRING".equals(upper) || "ERROR".equals(upper)) {
            return upper;
        }
        return "ALL";
    }

    private static String normalizeComplianceType(String type) {
        if (type == null || type.isBlank()) {
            return null;
        }
        String upper = type.strip().toUpperCase(Locale.ROOT);
        if ("DEAUTHORIZE".equals(upper) || "DATA_DELETION".equals(upper)) {
            return upper;
        }
        return null;
    }
}
