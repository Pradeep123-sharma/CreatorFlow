CREATE TABLE automation_public_replies (

    id BIGINT AUTO_INCREMENT PRIMARY KEY,

    automation_rule_id BIGINT NOT NULL,

    reply_message VARCHAR(1000) NOT NULL,

    position INT NOT NULL DEFAULT 0,

    active BOOLEAN NOT NULL DEFAULT TRUE,

    created_at TIMESTAMP NOT NULL
        DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_automation_public_reply_rule
        FOREIGN KEY (automation_rule_id)
        REFERENCES automation_rules(id)
        ON DELETE CASCADE,

    CONSTRAINT chk_automation_public_reply_non_blank
        CHECK (CHAR_LENGTH(TRIM(reply_message)) > 0),

    CONSTRAINT chk_automation_public_reply_position
        CHECK (position >= 0),

    INDEX idx_automation_public_reply_rule (
        automation_rule_id,
        position,
        id
    )
);
