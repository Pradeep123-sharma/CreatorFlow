ALTER TABLE automation_rules
    ADD COLUMN follow_gate_enabled BOOLEAN NOT NULL DEFAULT FALSE AFTER priority,
    ADD COLUMN follow_gate_message VARCHAR(640) NULL AFTER follow_gate_enabled;

ALTER TABLE message_deliveries
    DROP CHECK chk_delivery_status,
    ADD CONSTRAINT chk_delivery_status CHECK (
        status IN (
            'PENDING',
            'PROCESSING',
            'SENT',
            'FAILED',
            'SKIPPED',
            'UNKNOWN',
            'AWAITING_FOLLOW'
        )
    );

CREATE TABLE follow_gate_sessions (

    id BIGINT AUTO_INCREMENT PRIMARY KEY,

    gate_token VARCHAR(64) NOT NULL,

    user_id BIGINT NOT NULL,

    instagram_account_id BIGINT NOT NULL,

    automation_rule_id BIGINT NOT NULL,

    webhook_event_id BIGINT NULL,

    message_delivery_id BIGINT NULL,

    ig_account_id VARCHAR(100) NOT NULL,

    ig_username VARCHAR(255) NOT NULL,

    comment_id VARCHAR(100) NOT NULL,

    commenter_id VARCHAR(100) NOT NULL,

    recipient_ig_id VARCHAR(100) NULL,

    target_reply_message TEXT NOT NULL,

    target_dm_card_payload TEXT NULL,

    status VARCHAR(30) NOT NULL DEFAULT 'PENDING_FOLLOW',

    check_attempts INT NOT NULL DEFAULT 0,

    last_checked_at TIMESTAMP NULL,

    unlocked_at TIMESTAMP NULL,

    expires_at TIMESTAMP NOT NULL,

    created_at TIMESTAMP NOT NULL
        DEFAULT CURRENT_TIMESTAMP,

    updated_at TIMESTAMP NOT NULL
        DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,

    CONSTRAINT uk_follow_gate_token
        UNIQUE (gate_token),

    CONSTRAINT uk_follow_gate_delivery
        UNIQUE (message_delivery_id),

    CONSTRAINT chk_follow_gate_status
        CHECK (status IN ('PENDING_FOLLOW', 'UNLOCKED', 'EXPIRED')),

    CONSTRAINT fk_follow_gate_user
        FOREIGN KEY (user_id)
        REFERENCES users(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_follow_gate_account
        FOREIGN KEY (instagram_account_id)
        REFERENCES instagram_accounts(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_follow_gate_rule
        FOREIGN KEY (automation_rule_id)
        REFERENCES automation_rules(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_follow_gate_event
        FOREIGN KEY (webhook_event_id)
        REFERENCES instagram_webhook_events(id)
        ON DELETE SET NULL,

    CONSTRAINT fk_follow_gate_delivery
        FOREIGN KEY (message_delivery_id)
        REFERENCES message_deliveries(id)
        ON DELETE SET NULL,

    INDEX idx_follow_gate_lookup (ig_account_id, recipient_ig_id, status),
    INDEX idx_follow_gate_expires (status, expires_at)
);
