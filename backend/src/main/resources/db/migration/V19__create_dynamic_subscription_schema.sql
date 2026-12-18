CREATE TABLE subscription_plans (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    description TEXT NULL,
    price_minor BIGINT NOT NULL,
    currency CHAR(3) NOT NULL,
    billing_interval VARCHAR(10) NOT NULL,
    billing_interval_count INT NOT NULL DEFAULT 1,
    is_published BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,

    CONSTRAINT uq_subscription_plans_name
        UNIQUE (name),

    CONSTRAINT chk_subscription_plan_price
        CHECK (price_minor >= 0),

    CONSTRAINT chk_subscription_plan_currency
        CHECK (currency REGEXP '^[A-Z]{3}$'),

    CONSTRAINT chk_subscription_plan_billing_interval
        CHECK (billing_interval IN ('DAY', 'WEEK', 'MONTH', 'YEAR')),

    CONSTRAINT chk_subscription_plan_interval_count
        CHECK (billing_interval_count > 0),

    INDEX idx_subscription_plans_published (is_published)
);

CREATE TABLE plan_entitlements (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    plan_id BIGINT NOT NULL,
    entitlement_key VARCHAR(100) NOT NULL,
    entitlement_type VARCHAR(10) NOT NULL,
    boolean_value BOOLEAN NULL,
    numeric_value BIGINT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_plan_entitlements_plan
        FOREIGN KEY (plan_id)
        REFERENCES subscription_plans(id)
        ON DELETE CASCADE,

    CONSTRAINT uq_plan_entitlements_plan_key
        UNIQUE (plan_id, entitlement_key),

    CONSTRAINT chk_plan_entitlement_key
        CHECK (CHAR_LENGTH(TRIM(entitlement_key)) > 0),

    CONSTRAINT chk_plan_entitlement_type
        CHECK (entitlement_type IN ('BOOLEAN', 'INTEGER')),

    CONSTRAINT chk_plan_entitlement_value
        CHECK (
            (entitlement_type = 'BOOLEAN'
                AND boolean_value IS NOT NULL
                AND numeric_value IS NULL)
            OR
            (entitlement_type = 'INTEGER'
                AND boolean_value IS NULL
                AND numeric_value IS NOT NULL
                AND numeric_value >= 0)
        ),

    INDEX idx_plan_entitlements_plan (plan_id)
);

CREATE TABLE user_subscriptions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    plan_id BIGINT NOT NULL,
    price_minor BIGINT NOT NULL,
    currency CHAR(3) NOT NULL,
    billing_interval VARCHAR(10) NOT NULL,
    billing_interval_count INT NOT NULL,
    status VARCHAR(12) NOT NULL DEFAULT 'INCOMPLETE',
    starts_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,

    CONSTRAINT fk_user_subscriptions_user
        FOREIGN KEY (user_id)
        REFERENCES users(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_user_subscriptions_plan
        FOREIGN KEY (plan_id)
        REFERENCES subscription_plans(id)
        ON DELETE RESTRICT,

    CONSTRAINT chk_user_subscription_price
        CHECK (price_minor >= 0),

    CONSTRAINT chk_user_subscription_currency
        CHECK (currency REGEXP '^[A-Z]{3}$'),

    CONSTRAINT chk_user_subscription_billing_interval
        CHECK (billing_interval IN ('DAY', 'WEEK', 'MONTH', 'YEAR')),

    CONSTRAINT chk_user_subscription_interval_count
        CHECK (billing_interval_count > 0),

    CONSTRAINT chk_user_subscription_status
        CHECK (status IN ('INCOMPLETE', 'TRIALING', 'ACTIVE', 'PAST_DUE', 'CANCELED', 'EXPIRED')),

    CONSTRAINT chk_user_subscription_expiry
        CHECK (expires_at IS NULL OR expires_at > starts_at),

    INDEX idx_user_subscriptions_user_status (user_id, status),
    INDEX idx_user_subscriptions_plan (plan_id),
    INDEX idx_user_subscriptions_status_expiry (status, expires_at)
);
