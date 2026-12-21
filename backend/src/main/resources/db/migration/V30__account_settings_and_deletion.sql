ALTER TABLE users
    ADD COLUMN full_name VARCHAR(120) NULL AFTER email,
    ADD COLUMN pending_email VARCHAR(255) NULL AFTER email_verified_at,
    ADD COLUMN deleted BOOLEAN NOT NULL DEFAULT FALSE AFTER suspended_reason,
    ADD COLUMN deleted_at TIMESTAMP NULL AFTER deleted,
    ADD COLUMN deletion_status VARCHAR(20) NOT NULL DEFAULT 'NONE' AFTER deleted_at,
    ADD CONSTRAINT chk_users_deletion_status
        CHECK (deletion_status IN ('NONE', 'PROCESSING', 'COMPLETED'));

CREATE INDEX idx_users_deleted
    ON users (deleted);

ALTER TABLE auth_action_tokens
    DROP CHECK chk_auth_action_token_type,
    ADD CONSTRAINT chk_auth_action_token_type
        CHECK (token_type IN ('EMAIL_VERIFICATION', 'PASSWORD_RESET', 'EMAIL_CHANGE'));

CREATE TABLE user_sessions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    session_id_hash VARCHAR(64) NOT NULL,
    session_version BIGINT NOT NULL,
    user_agent VARCHAR(255) NULL,
    ip_address VARCHAR(64) NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_active_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    revoked_at TIMESTAMP NULL,

    CONSTRAINT fk_user_sessions_user
        FOREIGN KEY (user_id)
        REFERENCES users(id)
        ON DELETE CASCADE,

    CONSTRAINT uq_user_sessions_hash
        UNIQUE (session_id_hash),

    INDEX idx_user_sessions_user_active (user_id, revoked_at, last_active_at)
);
