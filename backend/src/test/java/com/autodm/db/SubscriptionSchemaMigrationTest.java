package com.autodm.db;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class SubscriptionSchemaMigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void verifyTestDatabase() throws SQLException {
        try (var connection = dataSource.getConnection()) {
            org.junit.jupiter.api.Assertions.assertTrue(
                    "auto_dm_test".equals(connection.getCatalog()) || "auto_dm_test_isolated".equals(connection.getCatalog()),
                    "Subscription schema tests must run only on auto_dm_test or auto_dm_test_isolated");
        }
    }

    @Test
    void shouldCreateConfigurablePlansEntitlementsAndSubscriptionSnapshots() {
        String planName = "schema-test-" + UUID.randomUUID();

        assertEquals(3L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables " +
                        "WHERE table_schema = DATABASE() " +
                        "AND table_name IN ('subscription_plans', 'plan_entitlements', 'user_subscriptions')",
                Long.class));
        assertEquals(4L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables " +
                        "WHERE table_schema = DATABASE() " +
                        "AND table_name IN ('users', 'instagram_accounts', 'automation_rules', 'monthly_dm_usage')",
                Long.class));

        jdbcTemplate.update(
                "INSERT INTO subscription_plans " +
                        "(name, price_minor, currency, billing_interval, billing_interval_count) " +
                        "VALUES (?, ?, ?, ?, ?)",
                planName, 1250L, "EUR", "MONTH", 1);
        Long planId = jdbcTemplate.queryForObject(
                "SELECT id FROM subscription_plans WHERE name = ?", Long.class, planName);
        assertEquals(Boolean.FALSE, jdbcTemplate.queryForObject(
                "SELECT is_published FROM subscription_plans WHERE id = ?", Boolean.class, planId));

        jdbcTemplate.update(
                "INSERT INTO plan_entitlements " +
                        "(plan_id, entitlement_key, entitlement_type, boolean_value) " +
                        "VALUES (?, ?, 'BOOLEAN', ?)",
                planId, "feature.enabled", true);
        jdbcTemplate.update(
                "INSERT INTO plan_entitlements " +
                        "(plan_id, entitlement_key, entitlement_type, numeric_value) " +
                        "VALUES (?, ?, 'INTEGER', ?)",
                planId, "feature.limit", 25L);

        String email = "subscription-schema-" + UUID.randomUUID() + "@example.com";
        jdbcTemplate.update(
                "INSERT INTO users (email, password_hash) VALUES (?, ?)",
                email, "test-password-hash");
        Long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM users WHERE email = ?", Long.class, email);

        jdbcTemplate.update(
                "INSERT INTO user_subscriptions " +
                        "(user_id, plan_id, price_minor, currency, billing_interval, billing_interval_count, status, expires_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, DATE_ADD(CURRENT_TIMESTAMP, INTERVAL 30 DAY))",
                userId, planId, 1250L, "EUR", "MONTH", 1, "ACTIVE");
        Long subscriptionId = jdbcTemplate.queryForObject(
                "SELECT id FROM user_subscriptions WHERE user_id = ?", Long.class, userId);

        jdbcTemplate.update(
                "UPDATE subscription_plans SET price_minor = ?, currency = ? WHERE id = ?",
                2500L, "USD", planId);

        assertEquals(1250L, jdbcTemplate.queryForObject(
                "SELECT price_minor FROM user_subscriptions WHERE id = ?", Long.class, subscriptionId));
        assertEquals("EUR", jdbcTemplate.queryForObject(
                "SELECT currency FROM user_subscriptions WHERE id = ?", String.class, subscriptionId));
        assertEquals("ACTIVE", jdbcTemplate.queryForObject(
                "SELECT status FROM user_subscriptions WHERE id = ?", String.class, subscriptionId));
        assertNotNull(jdbcTemplate.queryForObject(
                "SELECT expires_at FROM user_subscriptions WHERE id = ?", java.sql.Timestamp.class, subscriptionId));
        assertEquals(2L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM plan_entitlements WHERE plan_id = ?", Long.class, planId));
    }

    @Test
    void shouldRejectInvalidPlanPricesCurrenciesAndBillingIntervals() {
        assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
                "INSERT INTO subscription_plans (name, price_minor, currency, billing_interval) " +
                        "VALUES (?, ?, ?, ?)",
                "negative-price-" + UUID.randomUUID(), -1L, "USD", "MONTH"));
        assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
                "INSERT INTO subscription_plans (name, price_minor, currency, billing_interval) " +
                        "VALUES (?, ?, ?, ?)",
                "invalid-currency-" + UUID.randomUUID(), 100L, "US", "MONTH"));
        assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
                "INSERT INTO subscription_plans (name, price_minor, currency, billing_interval) " +
                        "VALUES (?, ?, ?, ?)",
                "invalid-interval-" + UUID.randomUUID(), 100L, "USD", "FORTNIGHT"));
    }
}
