ALTER TABLE subscription_plans
    ADD COLUMN is_default BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN default_slot TINYINT GENERATED ALWAYS AS (CASE WHEN is_default THEN 1 ELSE NULL END) STORED,
    ADD CONSTRAINT uq_subscription_plans_single_default UNIQUE (default_slot);
