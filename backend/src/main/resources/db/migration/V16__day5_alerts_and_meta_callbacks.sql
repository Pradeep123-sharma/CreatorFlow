ALTER TABLE instagram_accounts
    ADD COLUMN meta_user_id VARCHAR(100) NULL AFTER ig_user_id,
    ADD COLUMN token_refresh_attempted_at TIMESTAMP NULL AFTER token_expires_at,
    ADD COLUMN token_refresh_error VARCHAR(255) NULL AFTER token_refresh_attempted_at,
    ADD COLUMN expiry_alert_sent_for_expiry TIMESTAMP NULL AFTER token_refresh_error;

CREATE INDEX idx_instagram_meta_user_id
    ON instagram_accounts (meta_user_id);

CREATE INDEX idx_instagram_token_expires
    ON instagram_accounts (token_expires_at);

CREATE TABLE monthly_dm_usage_alerts (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    usage_month VARCHAR(7) NOT NULL,
    threshold_percent INT NOT NULL,
    sent_count_at_alert BIGINT NOT NULL,
    monthly_limit BIGINT NOT NULL,
    sent_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_usage_alert_user
        FOREIGN KEY (user_id)
        REFERENCES users(id)
        ON DELETE CASCADE,

    CONSTRAINT uk_usage_alert_user_month_threshold
        UNIQUE (user_id, usage_month, threshold_percent),

    CONSTRAINT chk_usage_alert_threshold
        CHECK (threshold_percent IN (80, 100)),

    INDEX idx_usage_alert_sent_at (sent_at)
);

CREATE TABLE meta_compliance_requests (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_type VARCHAR(30) NOT NULL,
    meta_user_id VARCHAR(100) NOT NULL,
    confirmation_code VARCHAR(64) NOT NULL,
    status VARCHAR(30) NOT NULL,
    accounts_affected INT NOT NULL DEFAULT 0,
    details VARCHAR(500) NULL,
    requested_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at TIMESTAMP NULL,

    CONSTRAINT uk_meta_compliance_code
        UNIQUE (confirmation_code),

    CONSTRAINT chk_meta_compliance_type
        CHECK (request_type IN ('DEAUTHORIZE', 'DATA_DELETION')),

    CONSTRAINT chk_meta_compliance_status
        CHECK (status IN ('COMPLETED', 'FAILED')),

    INDEX idx_meta_compliance_user (meta_user_id),
    INDEX idx_meta_compliance_requested_at (requested_at)
);
