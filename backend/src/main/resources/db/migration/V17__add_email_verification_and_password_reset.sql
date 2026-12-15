ALTER TABLE users
    ADD COLUMN email_verified BOOLEAN NOT NULL DEFAULT FALSE AFTER password_hash,
    ADD COLUMN email_verified_at TIMESTAMP NULL AFTER email_verified;

CREATE TABLE auth_action_tokens (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    token_type VARCHAR(32) NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    used_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_auth_action_token_user
        FOREIGN KEY (user_id)
        REFERENCES users(id)
        ON DELETE CASCADE,

    CONSTRAINT uk_auth_action_token_hash
        UNIQUE (token_hash),

    CONSTRAINT chk_auth_action_token_type
        CHECK (token_type IN ('EMAIL_VERIFICATION', 'PASSWORD_RESET')),

    INDEX idx_auth_action_token_user_type (user_id, token_type),
    INDEX idx_auth_action_token_expires (expires_at)
);
