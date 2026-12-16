ALTER TABLE users
    ADD COLUMN role VARCHAR(20) NOT NULL DEFAULT 'USER' AFTER email_verified_at,
    ADD COLUMN suspended BOOLEAN NOT NULL DEFAULT FALSE AFTER role,
    ADD COLUMN suspended_at TIMESTAMP NULL AFTER suspended,
    ADD COLUMN suspended_reason VARCHAR(255) NULL AFTER suspended_at,
    ADD CONSTRAINT chk_users_role CHECK (role IN ('USER', 'ADMIN'));

CREATE INDEX idx_users_role_suspended
    ON users (role, suspended);

CREATE TABLE admin_audit_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    admin_user_id BIGINT NULL,
    admin_email VARCHAR(255) NOT NULL,
    action VARCHAR(64) NOT NULL,
    target_type VARCHAR(64) NOT NULL,
    target_id VARCHAR(100) NULL,
    details VARCHAR(500) NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_admin_audit_admin_user
        FOREIGN KEY (admin_user_id)
        REFERENCES users(id)
        ON DELETE SET NULL,

    INDEX idx_admin_audit_created_at (created_at),
    INDEX idx_admin_audit_admin_created (admin_user_id, created_at)
);
