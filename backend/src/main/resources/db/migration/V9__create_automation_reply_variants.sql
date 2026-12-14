CREATE TABLE automation_reply_variants (

    id BIGINT AUTO_INCREMENT PRIMARY KEY,

    automation_rule_id BIGINT NOT NULL,

    reply_message TEXT NOT NULL,

    weight INT NOT NULL DEFAULT 1,

    position INT NOT NULL DEFAULT 0,

    active BOOLEAN NOT NULL DEFAULT TRUE,

    created_at TIMESTAMP NOT NULL
        DEFAULT CURRENT_TIMESTAMP,

    updated_at TIMESTAMP NOT NULL
        DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,

    CONSTRAINT fk_reply_variant_rule
        FOREIGN KEY (automation_rule_id)
        REFERENCES automation_rules(id)
        ON DELETE CASCADE,

    CONSTRAINT chk_reply_variant_message
        CHECK (CHAR_LENGTH(TRIM(reply_message)) > 0),

    CONSTRAINT chk_reply_variant_weight
        CHECK (weight > 0),

    CONSTRAINT chk_reply_variant_position
        CHECK (position >= 0),

    INDEX idx_reply_variants_rule_active_pos (
        automation_rule_id,
        active,
        position,
        id
    )
);

INSERT INTO automation_reply_variants (
    automation_rule_id,
    reply_message,
    weight,
    position,
    active
)
SELECT
    id,
    reply_message,
    1,
    0,
    TRUE
FROM automation_rules;

ALTER TABLE automation_rules
    DROP CHECK chk_automation_reply,
    DROP COLUMN reply_message;

ALTER TABLE message_deliveries
    ADD COLUMN reply_variant_id BIGINT NULL AFTER automation_rule_id,
    ADD CONSTRAINT fk_delivery_reply_variant
        FOREIGN KEY (reply_variant_id)
        REFERENCES automation_reply_variants(id)
        ON DELETE SET NULL;
