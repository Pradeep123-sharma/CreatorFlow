
CREATE TABLE automation_rules (

    id BIGINT AUTO_INCREMENT PRIMARY KEY,

    instagram_account_id BIGINT NOT NULL,

    name VARCHAR(150) NOT NULL,

    keyword VARCHAR(255) NOT NULL,

    match_type VARCHAR(30) NOT NULL DEFAULT 'EXACT',

    media_id VARCHAR(100) NULL,

    reply_message TEXT NOT NULL,

    active BOOLEAN NOT NULL DEFAULT TRUE,

    priority INT NOT NULL DEFAULT 100,

    created_at TIMESTAMP NOT NULL
        DEFAULT CURRENT_TIMESTAMP,

    updated_at TIMESTAMP NOT NULL
        DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,

    CONSTRAINT fk_automation_rule_account
        FOREIGN KEY (instagram_account_id)
        REFERENCES instagram_accounts(id)
        ON DELETE CASCADE,

    CONSTRAINT chk_automation_match_type
        CHECK (match_type IN ('EXACT', 'CONTAINS')),

    CONSTRAINT chk_automation_priority
        CHECK (priority >= 0),

    CONSTRAINT chk_automation_keyword
        CHECK (CHAR_LENGTH(TRIM(keyword)) > 0),

    CONSTRAINT chk_automation_reply
        CHECK (CHAR_LENGTH(TRIM(reply_message)) > 0),

    INDEX idx_automation_account_active (
        instagram_account_id,
        active,
        priority
    ),

    INDEX idx_automation_account_media (
        instagram_account_id,
        media_id
    )
);
