CREATE TABLE activity_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    instagram_account_id BIGINT NULL,
    automation_rule_id BIGINT NULL,
    webhook_event_id BIGINT NULL,
    ig_account_id VARCHAR(100) NULL,
    instagram_username VARCHAR(255) NULL,
    comment_id VARCHAR(100) NULL,
    commenter_username VARCHAR(255) NULL,
    event_type VARCHAR(30) NOT NULL,
    rule_name VARCHAR(255) NULL,
    comment_text TEXT NULL,
    details VARCHAR(500) NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_activity_user
        FOREIGN KEY (user_id)
        REFERENCES users(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_activity_account
        FOREIGN KEY (instagram_account_id)
        REFERENCES instagram_accounts(id)
        ON DELETE SET NULL,

    CONSTRAINT fk_activity_rule
        FOREIGN KEY (automation_rule_id)
        REFERENCES automation_rules(id)
        ON DELETE SET NULL,

    CONSTRAINT fk_activity_webhook_event
        FOREIGN KEY (webhook_event_id)
        REFERENCES instagram_webhook_events(id)
        ON DELETE SET NULL,

    CONSTRAINT chk_activity_event_type
        CHECK (
            event_type IN (
                'COMMENT_RECEIVED',
                'MATCHED',
                'DM_SENT',
                'FAILED',
                'GATE_BLOCKED'
            )
        ),

    INDEX idx_activity_user_id (user_id, id),
    INDEX idx_activity_account_id (instagram_account_id, id),
    INDEX idx_activity_created_at (created_at)
);

CREATE TABLE monthly_dm_usage (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    instagram_account_id BIGINT NOT NULL,
    usage_month VARCHAR(7) NOT NULL,
    sent_count BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    CONSTRAINT fk_monthly_dm_user
        FOREIGN KEY (user_id)
        REFERENCES users(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_monthly_dm_account
        FOREIGN KEY (instagram_account_id)
        REFERENCES instagram_accounts(id)
        ON DELETE CASCADE,

    CONSTRAINT uk_monthly_dm_account_month
        UNIQUE (instagram_account_id, usage_month),

    CONSTRAINT chk_monthly_dm_sent_count
        CHECK (sent_count >= 0),

    INDEX idx_monthly_dm_user_month (user_id, usage_month)
);
