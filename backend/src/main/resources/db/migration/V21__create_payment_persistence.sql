CREATE TABLE payment_transactions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    merchant_transaction_id VARCHAR(100) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    user_id BIGINT NOT NULL,
    plan_id BIGINT NOT NULL,
    plan_name_snapshot VARCHAR(100) NOT NULL,
    provider VARCHAR(10) NOT NULL,
    amount_minor BIGINT NOT NULL,
    currency CHAR(3) NOT NULL,
    price_minor_snapshot BIGINT NOT NULL,
    currency_snapshot CHAR(3) NOT NULL,
    billing_interval_snapshot VARCHAR(10) NOT NULL,
    billing_interval_count_snapshot INT NOT NULL,
    status VARCHAR(12) NOT NULL DEFAULT 'CREATED',
    provider_transaction_reference VARCHAR(255) NULL,
    activated_subscription_id BIGINT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,
    completed_at TIMESTAMP NULL,

    CONSTRAINT fk_payment_transactions_user
        FOREIGN KEY (user_id)
        REFERENCES users(id)
        ON DELETE RESTRICT,

    CONSTRAINT fk_payment_transactions_plan
        FOREIGN KEY (plan_id)
        REFERENCES subscription_plans(id)
        ON DELETE RESTRICT,

    CONSTRAINT fk_payment_transactions_subscription
        FOREIGN KEY (activated_subscription_id)
        REFERENCES user_subscriptions(id)
        ON DELETE SET NULL,

    CONSTRAINT uq_payment_transactions_merchant_id
        UNIQUE (merchant_transaction_id),

    CONSTRAINT uq_payment_transactions_user_idempotency
        UNIQUE (user_id, idempotency_key),

    CONSTRAINT uq_payment_transactions_provider_reference
        UNIQUE (provider, provider_transaction_reference),

    CONSTRAINT chk_payment_transactions_merchant_id
        CHECK (CHAR_LENGTH(TRIM(merchant_transaction_id)) > 0),

    CONSTRAINT chk_payment_transactions_idempotency_key
        CHECK (CHAR_LENGTH(TRIM(idempotency_key)) > 0),

    CONSTRAINT chk_payment_transactions_plan_name
        CHECK (CHAR_LENGTH(TRIM(plan_name_snapshot)) > 0),

    CONSTRAINT chk_payment_transactions_provider
        CHECK (provider IN ('MOCK', 'PAYU')),

    CONSTRAINT chk_payment_transactions_amount
        CHECK (amount_minor >= 0 AND price_minor_snapshot >= 0),

    CONSTRAINT chk_payment_transactions_currency
        CHECK (
            currency REGEXP '^[A-Z]{3}$'
            AND currency_snapshot REGEXP '^[A-Z]{3}$'
        ),

    CONSTRAINT chk_payment_transactions_billing_interval
        CHECK (billing_interval_snapshot IN ('DAY', 'WEEK', 'MONTH', 'YEAR')),

    CONSTRAINT chk_payment_transactions_interval_count
        CHECK (billing_interval_count_snapshot > 0),

    CONSTRAINT chk_payment_transactions_status
        CHECK (status IN ('CREATED', 'PENDING', 'SUCCEEDED', 'FAILED', 'CANCELLED')),

    INDEX idx_payment_transactions_user_created (user_id, created_at),
    INDEX idx_payment_transactions_plan (plan_id),
    INDEX idx_payment_transactions_status_created (status, created_at),
    INDEX idx_payment_transactions_subscription (activated_subscription_id)
);

CREATE TABLE payment_entitlement_snapshots (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    payment_transaction_id BIGINT NOT NULL,
    entitlement_key VARCHAR(100) NOT NULL,
    entitlement_type VARCHAR(10) NOT NULL,
    boolean_value BOOLEAN NULL,
    numeric_value BIGINT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_payment_entitlement_snapshots_transaction
        FOREIGN KEY (payment_transaction_id)
        REFERENCES payment_transactions(id)
        ON DELETE RESTRICT,

    CONSTRAINT uq_payment_entitlement_snapshots_transaction_key
        UNIQUE (payment_transaction_id, entitlement_key),

    CONSTRAINT chk_payment_entitlement_snapshots_key
        CHECK (CHAR_LENGTH(TRIM(entitlement_key)) > 0),

    CONSTRAINT chk_payment_entitlement_snapshots_type
        CHECK (entitlement_type IN ('BOOLEAN', 'INTEGER')),

    CONSTRAINT chk_payment_entitlement_snapshots_value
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

    INDEX idx_payment_entitlement_snapshots_transaction (payment_transaction_id)
);

CREATE TABLE payment_events (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    payment_transaction_id BIGINT NOT NULL,
    provider VARCHAR(10) NOT NULL,
    provider_event_id VARCHAR(255) NOT NULL,
    event_type VARCHAR(100) NOT NULL,
    processing_status VARCHAR(12) NOT NULL DEFAULT 'RECEIVED',
    verification_status VARCHAR(10) NOT NULL DEFAULT 'PENDING',
    received_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    verified_at TIMESTAMP NULL,
    processed_at TIMESTAMP NULL,

    CONSTRAINT fk_payment_events_transaction
        FOREIGN KEY (payment_transaction_id)
        REFERENCES payment_transactions(id)
        ON DELETE RESTRICT,

    CONSTRAINT uq_payment_events_provider_event
        UNIQUE (provider, provider_event_id),

    CONSTRAINT chk_payment_events_provider
        CHECK (provider IN ('MOCK', 'PAYU')),

    CONSTRAINT chk_payment_events_provider_event_id
        CHECK (CHAR_LENGTH(TRIM(provider_event_id)) > 0),

    CONSTRAINT chk_payment_events_type
        CHECK (CHAR_LENGTH(TRIM(event_type)) > 0),

    CONSTRAINT chk_payment_events_processing_status
        CHECK (processing_status IN ('RECEIVED', 'PROCESSING', 'PROCESSED', 'FAILED')),

    CONSTRAINT chk_payment_events_verification_status
        CHECK (verification_status IN ('PENDING', 'VERIFIED', 'REJECTED')),

    INDEX idx_payment_events_transaction_received (payment_transaction_id, received_at),
    INDEX idx_payment_events_processing (processing_status, verification_status, received_at)
);
