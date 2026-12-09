ALTER TABLE instagram_webhook_events
    ADD COLUMN next_attempt_at TIMESTAMP NULL AFTER locked_by,
    ADD COLUMN last_error_code VARCHAR(100) NULL AFTER next_attempt_at;

CREATE INDEX idx_webhook_claimable
    ON instagram_webhook_events (status, next_attempt_at, locked_until, id);

CREATE INDEX idx_webhook_cleanup
    ON instagram_webhook_events (status, processed_at);

CREATE INDEX idx_delivery_user_status_created
    ON message_deliveries (user_id, status, created_at DESC, id DESC);

CREATE INDEX idx_delivery_user_account_created
    ON message_deliveries (user_id, instagram_account_id, created_at DESC, id DESC);

CREATE INDEX idx_delivery_cleanup
    ON message_deliveries (status, created_at);

CREATE TABLE auth_rate_limits (
    bucket_key VARCHAR(255) NOT NULL PRIMARY KEY,
    window_start_ms BIGINT NOT NULL,
    request_count INT NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    INDEX idx_auth_rate_limit_expires (expires_at)
);
