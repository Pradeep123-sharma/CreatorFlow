CREATE TABLE automation_rule_media (

    id BIGINT AUTO_INCREMENT PRIMARY KEY,

    automation_rule_id BIGINT NOT NULL,

    media_id VARCHAR(100) NOT NULL,

    created_at TIMESTAMP NOT NULL
        DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_automation_rule_media_rule
        FOREIGN KEY (automation_rule_id)
        REFERENCES automation_rules(id)
        ON DELETE CASCADE,

    CONSTRAINT uk_automation_rule_media_value
        UNIQUE (automation_rule_id, media_id),

    INDEX idx_automation_rule_media_media (
        media_id,
        automation_rule_id
    )
);

INSERT INTO automation_rule_media (
    automation_rule_id,
    media_id
)
SELECT
    id,
    media_id
FROM automation_rules
WHERE media_id IS NOT NULL
  AND CHAR_LENGTH(TRIM(media_id)) > 0;
