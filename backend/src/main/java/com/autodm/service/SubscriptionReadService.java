package com.autodm.service;

import com.autodm.dto.CurrentSubscriptionDetails;
import com.autodm.dto.CurrentSubscriptionResponse;
import com.autodm.dto.PlanEntitlementResponse;
import com.autodm.dto.SubscriptionUsageResponse;
import com.autodm.entity.PlanEntitlement;
import com.autodm.entity.UserSubscription;
import com.autodm.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
public class SubscriptionReadService {

    private static final String MONTHLY_DM_ENTITLEMENT = "monthly_dm";

    private final UserRepository userRepository;
    private final SubscriptionService subscriptionService;
    private final EntitlementService entitlementService;
    private final UsageQuotaService usageQuotaService;

    public SubscriptionReadService(
            UserRepository userRepository,
            SubscriptionService subscriptionService,
            EntitlementService entitlementService,
            UsageQuotaService usageQuotaService
    ) {
        this.userRepository = userRepository;
        this.subscriptionService = subscriptionService;
        this.entitlementService = entitlementService;
        this.usageQuotaService = usageQuotaService;
    }

    @Transactional
    public CurrentSubscriptionResponse getCurrentSubscription(String principalName) {
        Long userId = resolveUserId(principalName);
        subscriptionService.ensureDefaultFreeSubscriptionIfEligible(userId);
        Optional<UserSubscription> current = subscriptionService.getCurrentActiveSubscription(userId);
        if (current.isEmpty()) {
            return new CurrentSubscriptionResponse(
                    EntitlementResult.Status.NO_ACTIVE_SUBSCRIPTION.name(),
                    null,
                    List.of()
            );
        }

        UserSubscription subscription = current.get();
        EntitlementResult<List<PlanEntitlement>> entitlements =
                entitlementService.getPlanEntitlements(userId);
        List<PlanEntitlementResponse> responseEntitlements = entitlements.value()
                .orElse(List.of())
                .stream()
                .map(this::toResponse)
                .toList();

        return new CurrentSubscriptionResponse(
                entitlements.status().name(),
                new CurrentSubscriptionDetails(
                        subscription.getId(),
                        subscription.getPlan().getId(),
                        subscription.getPlan().getName(),
                        subscription.getPriceMinor(),
                        subscription.getCurrency(),
                        subscription.getBillingInterval(),
                        subscription.getBillingIntervalCount(),
                        subscription.getStatus(),
                        subscription.getStartsAt(),
                        subscription.getExpiresAt()
                ),
                responseEntitlements
        );
    }

    @Transactional
    public SubscriptionUsageResponse getCurrentUsage(String principalName) {
        Long userId = resolveUserId(principalName);
        subscriptionService.ensureDefaultFreeSubscriptionIfEligible(userId);
        EntitlementResult<QuotaSnapshot> usage =
                usageQuotaService.getUsage(userId, MONTHLY_DM_ENTITLEMENT);
        return usage.value()
                .map(snapshot -> new SubscriptionUsageResponse(
                        usage.status().name(),
                        snapshot.usageMonth(),
                        snapshot.limit(),
                        snapshot.used(),
                        snapshot.reserved(),
                        snapshot.remaining()
                ))
                .orElseGet(() -> new SubscriptionUsageResponse(
                        usage.status().name(),
                        null,
                        null,
                        null,
                        null,
                        null
                ));
    }

    private Long resolveUserId(String principalName) {
        String email = principalName == null
                ? ""
                : principalName.trim().toLowerCase(Locale.ROOT);
        return userRepository.findByEmail(email)
                .map(user -> user.getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Authenticated user no longer exists"
                ));
    }

    private PlanEntitlementResponse toResponse(PlanEntitlement entitlement) {
        return new PlanEntitlementResponse(
                entitlement.getEntitlementKey(),
                entitlement.getEntitlementType(),
                entitlement.getBooleanValue(),
                entitlement.getNumericValue()
        );
    }
}
