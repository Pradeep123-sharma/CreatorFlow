
CREATE TABLE message_deliveries (

    id BIGINT AUTO_INCREMENT PRIMARY KEY,

    webhook_event_id BIGINT NULL,

    user_id BIGINT NULL,

    instagram_account_id BIGINT NULL,

    automation_rule_id BIGINT NULL,

    ig_account_id VARCHAR(100) NOT NULL,

    comment_id VARCHAR(100) NOT NULL,

    reply_message TEXT NOT NULL,

    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',

    attempt_count INT NOT NULL DEFAULT 0,

    meta_message_id VARCHAR(255) NULL,

    meta_recipient_id VARCHAR(100) NULL,

    error_code VARCHAR(100) NULL,

    created_at TIMESTAMP NOT NULL
        DEFAULT CURRENT_TIMESTAMP,

    updated_at TIMESTAMP NOT NULL
        DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,

    sent_at TIMESTAMP NULL,

    CONSTRAINT fk_delivery_webhook_event
        FOREIGN KEY (webhook_event_id)
        REFERENCES instagram_webhook_events(id)
        ON DELETE SET NULL,

    CONSTRAINT fk_delivery_user
        FOREIGN KEY (user_id)
        REFERENCES users(id)
        ON DELETE SET NULL,

    CONSTRAINT fk_delivery_account
        FOREIGN KEY (instagram_account_id)
        REFERENCES instagram_accounts(id)
        ON DELETE SET NULL,

    CONSTRAINT fk_delivery_rule
        FOREIGN KEY (automation_rule_id)
        REFERENCES automation_rules(id)
        ON DELETE SET NULL,

    CONSTRAINT uk_delivery_account_comment
        UNIQUE (ig_account_id, comment_id),

    CONSTRAINT chk_delivery_status
        CHECK (
            status IN (
                'PENDING',
                'PROCESSING',
                'SENT',
                'FAILED',
                'SKIPPED',
                'UNKNOWN'
            )
        ),

    CONSTRAINT chk_delivery_attempt_count
        CHECK (attempt_count >= 0),

    INDEX idx_delivery_status_created
        (status, created_at),

    INDEX idx_delivery_user_created
        (user_id, created_at),

    INDEX idx_delivery_account
        (instagram_account_id)

);
