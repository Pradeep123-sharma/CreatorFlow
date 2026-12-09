
CREATE TABLE instagram_webhook_events (

    id BIGINT AUTO_INCREMENT PRIMARY KEY,

    user_id BIGINT NOT NULL,
    instagram_account_id BIGINT NOT NULL,

    ig_account_id VARCHAR(100) NOT NULL,
    comment_id VARCHAR(100) NOT NULL,

    comment_text TEXT,
    commenter_id VARCHAR(100),
    commenter_username VARCHAR(255),

    media_id VARCHAR(100) NOT NULL,
    event_timestamp BIGINT,

    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    retry_count INT NOT NULL DEFAULT 0,

    created_at TIMESTAMP NOT NULL
        DEFAULT CURRENT_TIMESTAMP,

    processed_at TIMESTAMP NULL,

    CONSTRAINT fk_webhook_event_user
        FOREIGN KEY (user_id)
        REFERENCES users(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_webhook_event_account
        FOREIGN KEY (instagram_account_id)
        REFERENCES instagram_accounts(id)
        ON DELETE CASCADE,

    CONSTRAINT uk_webhook_account_comment
        UNIQUE (instagram_account_id, comment_id),

    INDEX idx_webhook_status_created
        (status, created_at),

    INDEX idx_webhook_user
        (user_id)

);
