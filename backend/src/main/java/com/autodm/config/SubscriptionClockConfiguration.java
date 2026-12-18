package com.autodm.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
public class SubscriptionClockConfiguration {

    @Bean
    public Clock subscriptionClock() {
        return Clock.systemUTC();
    }
}
