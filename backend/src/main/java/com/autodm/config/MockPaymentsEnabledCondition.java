package com.autodm.config;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

import java.util.Arrays;

public class MockPaymentsEnabledCondition implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        String[] activeProfiles = context.getEnvironment().getActiveProfiles();
        boolean allowedProfile = Arrays.stream(activeProfiles)
                .anyMatch(profile -> profile.equals("dev") || profile.equals("test"));
        boolean productionProfile = Arrays.stream(activeProfiles)
                .anyMatch(profile -> profile.equals("prod") || profile.equals("production"));

        return allowedProfile
                && !productionProfile
                && "MOCK".equalsIgnoreCase(context.getEnvironment()
                .getProperty("app.payment.provider", "DISABLED"))
                && context.getEnvironment()
                .getProperty("app.payment.mock.enabled", Boolean.class, false);
    }
}
