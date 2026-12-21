package com.autodm.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SubscriptionExpiryJob {
    private final SubscriptionService subscriptions;

    @Value("${app.role:all}")
    private String role;

    @Scheduled(fixedDelayString = "${app.subscription.expiry-delay-ms:60000}", initialDelay = 60000)
    public void expireDueSubscriptions() {
        if ("worker".equalsIgnoreCase(role) || "all".equalsIgnoreCase(role)) {
            subscriptions.expireSubscriptions();
        }
    }
}
