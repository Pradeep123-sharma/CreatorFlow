CREATE TABLE automation_dm_cards (

    id BIGINT AUTO_INCREMENT PRIMARY KEY,

    automation_rule_id BIGINT NOT NULL,

    template_type VARCHAR(30) NOT NULL DEFAULT 'GENERIC',

    title VARCHAR(640) NOT NULL,

    subtitle VARCHAR(255) NULL,

    image_url VARCHAR(2048) NULL,

    default_action_url VARCHAR(2048) NULL,

    active BOOLEAN NOT NULL DEFAULT TRUE,

    created_at TIMESTAMP NOT NULL
        DEFAULT CURRENT_TIMESTAMP,

    updated_at TIMESTAMP NOT NULL
        DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,

    CONSTRAINT fk_dm_card_rule
        FOREIGN KEY (automation_rule_id)
        REFERENCES automation_rules(id)
        ON DELETE CASCADE,

    CONSTRAINT uk_dm_card_rule
        UNIQUE (automation_rule_id),

    CONSTRAINT chk_dm_card_template_type
        CHECK (template_type IN ('GENERIC', 'BUTTON')),

    CONSTRAINT chk_dm_card_title
        CHECK (CHAR_LENGTH(TRIM(title)) > 0)
);

CREATE TABLE dm_card_buttons (

    id BIGINT AUTO_INCREMENT PRIMARY KEY,

    dm_card_id BIGINT NOT NULL,

    button_type VARCHAR(30) NOT NULL DEFAULT 'WEB_URL',

    title VARCHAR(40) NOT NULL,

    url VARCHAR(2048) NULL,

    payload VARCHAR(1000) NULL,

    position INT NOT NULL DEFAULT 0,

    CONSTRAINT fk_dm_card_button_card
        FOREIGN KEY (dm_card_id)
        REFERENCES automation_dm_cards(id)
        ON DELETE CASCADE,

    CONSTRAINT chk_dm_card_button_type
        CHECK (button_type IN ('WEB_URL', 'POSTBACK')),

    CONSTRAINT chk_dm_card_button_title
        CHECK (CHAR_LENGTH(TRIM(title)) > 0),

    CONSTRAINT chk_dm_card_button_position
        CHECK (position >= 0),

    INDEX idx_dm_card_buttons_card_pos (
        dm_card_id,
        position,
        id
    )
);

ALTER TABLE message_deliveries
    ADD COLUMN dm_card_id BIGINT NULL AFTER reply_variant_id,
    ADD COLUMN dm_card_payload TEXT NULL AFTER reply_message,
    ADD CONSTRAINT fk_delivery_dm_card
        FOREIGN KEY (dm_card_id)
        REFERENCES automation_dm_cards(id)
        ON DELETE SET NULL;
