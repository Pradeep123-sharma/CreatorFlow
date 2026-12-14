CREATE TABLE automation_keywords (

    id BIGINT AUTO_INCREMENT PRIMARY KEY,

    automation_rule_id BIGINT NOT NULL,

    keyword VARCHAR(255) NOT NULL,

    match_type VARCHAR(30) NOT NULL DEFAULT 'EXACT',

    created_at TIMESTAMP NOT NULL
        DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_automation_keyword_rule
        FOREIGN KEY (automation_rule_id)
        REFERENCES automation_rules(id)
        ON DELETE CASCADE,

    CONSTRAINT chk_automation_keyword_match_type
        CHECK (match_type IN ('EXACT', 'CONTAINS')),

    CONSTRAINT chk_automation_keyword_non_blank
        CHECK (CHAR_LENGTH(TRIM(keyword)) > 0),

    CONSTRAINT uk_automation_keyword_rule_value
        UNIQUE (automation_rule_id, keyword, match_type)
);

INSERT INTO automation_keywords (
    automation_rule_id,
    keyword,
    match_type
)
SELECT
    id,
    keyword,
    match_type
FROM automation_rules;

ALTER TABLE automation_rules
    DROP CHECK chk_automation_match_type,
    DROP CHECK chk_automation_keyword,
    DROP COLUMN keyword,
    DROP COLUMN match_type;
