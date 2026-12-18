ALTER TABLE monthly_dm_usage
    ADD COLUMN ig_user_id VARCHAR(100) NULL AFTER instagram_account_id;

UPDATE monthly_dm_usage m
JOIN instagram_accounts a ON m.instagram_account_id = a.id
SET m.ig_user_id = a.ig_user_id
WHERE m.ig_user_id IS NULL;

ALTER TABLE monthly_dm_usage
    DROP FOREIGN KEY fk_monthly_dm_account;

ALTER TABLE monthly_dm_usage
    MODIFY COLUMN instagram_account_id BIGINT NULL;

ALTER TABLE monthly_dm_usage
    ADD CONSTRAINT fk_monthly_dm_account
        FOREIGN KEY (instagram_account_id)
        REFERENCES instagram_accounts(id)
        ON DELETE SET NULL,
    ADD CONSTRAINT uk_monthly_dm_user_ig_month
        UNIQUE (user_id, ig_user_id, usage_month);
