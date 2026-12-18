CREATE TABLE monthly_ig_account_dm_usage (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    ig_user_id VARCHAR(100) NOT NULL,
    usage_month VARCHAR(7) NOT NULL,
    used_count BIGINT NOT NULL DEFAULT 0,
    reserved_count BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,

    CONSTRAINT uq_monthly_ig_account_dm_usage_ig_month
        UNIQUE (ig_user_id, usage_month),

    CONSTRAINT chk_monthly_ig_account_dm_usage_month
        CHECK (usage_month REGEXP '^[0-9]{4}-(0[1-9]|1[0-2])$'),

    CONSTRAINT chk_monthly_ig_account_dm_usage_used
        CHECK (used_count >= 0),

    CONSTRAINT chk_monthly_ig_account_dm_usage_reserved
        CHECK (reserved_count >= 0),

    INDEX idx_monthly_ig_account_dm_usage_month (usage_month)
);

INSERT INTO monthly_ig_account_dm_usage (ig_user_id, usage_month, used_count, reserved_count)
SELECT ig_user_id, usage_month, SUM(sent_count), 0
FROM monthly_dm_usage
WHERE ig_user_id IS NOT NULL
  AND CHAR_LENGTH(TRIM(ig_user_id)) > 0
GROUP BY ig_user_id, usage_month
ON DUPLICATE KEY UPDATE
    used_count = GREATEST(monthly_ig_account_dm_usage.used_count, VALUES(used_count));

ALTER TABLE delivery_quota_reservations
    ADD COLUMN ig_user_id VARCHAR(100) NULL AFTER usage_month,
    ADD COLUMN ig_reserved BOOLEAN NOT NULL DEFAULT FALSE AFTER ig_user_id;
