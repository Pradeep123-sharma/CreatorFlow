CREATE TABLE monthly_user_dm_usage (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    usage_month VARCHAR(7) NOT NULL,
    used_count BIGINT NOT NULL DEFAULT 0,
    reserved_count BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,

    CONSTRAINT fk_monthly_user_dm_usage_user
        FOREIGN KEY (user_id)
        REFERENCES users(id)
        ON DELETE CASCADE,

    CONSTRAINT uq_monthly_user_dm_usage_user_month
        UNIQUE (user_id, usage_month),

    CONSTRAINT chk_monthly_user_dm_usage_month
        CHECK (usage_month REGEXP '^[0-9]{4}-(0[1-9]|1[0-2])$'),

    CONSTRAINT chk_monthly_user_dm_usage_used
        CHECK (used_count >= 0),

    CONSTRAINT chk_monthly_user_dm_usage_reserved
        CHECK (reserved_count >= 0),

    INDEX idx_monthly_user_dm_usage_month (usage_month)
);

CREATE TABLE delivery_quota_reservations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    webhook_event_id BIGINT NOT NULL,
    latest_delivery_id BIGINT NULL,
    user_id BIGINT NOT NULL,
    usage_month VARCHAR(7) NOT NULL,
    status VARCHAR(10) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,

    CONSTRAINT fk_delivery_quota_reservations_user
        FOREIGN KEY (user_id)
        REFERENCES users(id)
        ON DELETE CASCADE,

    CONSTRAINT uq_delivery_quota_reservations_event
        UNIQUE (webhook_event_id),

    CONSTRAINT uq_delivery_quota_reservations_delivery
        UNIQUE (latest_delivery_id),

    CONSTRAINT chk_delivery_quota_reservations_month
        CHECK (usage_month REGEXP '^[0-9]{4}-(0[1-9]|1[0-2])$'),

    CONSTRAINT chk_delivery_quota_reservations_status
        CHECK (status IN ('PENDING', 'RESERVED', 'UNKNOWN', 'COMMITTED', 'RELEASED')),

    INDEX idx_delivery_quota_reservations_user_month (user_id, usage_month, status),
    INDEX idx_delivery_quota_reservations_status_updated (status, updated_at)
);
