ALTER TABLE subscription_plans
    ADD COLUMN code VARCHAR(50) NULL,
    ADD COLUMN reference_price_minor BIGINT NULL,
    ADD COLUMN is_active BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN is_enterprise BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN badge_text VARCHAR(50) NULL,
    ADD COLUMN enterprise_limits TEXT NULL,
    ADD CONSTRAINT uq_subscription_plans_code UNIQUE (code),
    ADD CONSTRAINT chk_subscription_plan_ref_price
        CHECK (reference_price_minor IS NULL OR reference_price_minor >= 0),
    ADD INDEX idx_subscription_plans_published_active (is_published, is_active);

INSERT INTO subscription_plans (
    code,
    name,
    description,
    price_minor,
    reference_price_minor,
    currency,
    billing_interval,
    billing_interval_count,
    is_published,
    is_active,
    is_enterprise,
    badge_text
)
SELECT
    'CREATOR_MONTHLY',
    'Creator Monthly',
    'Solo-account Instagram DM automation billed monthly.',
    19900,
    NULL,
    'INR',
    'MONTH',
    1,
    TRUE,
    TRUE,
    FALSE,
    NULL
WHERE NOT EXISTS (
    SELECT 1 FROM subscription_plans WHERE code = 'CREATOR_MONTHLY' OR name = 'Creator Monthly'
);

INSERT INTO subscription_plans (
    code,
    name,
    description,
    price_minor,
    reference_price_minor,
    currency,
    billing_interval,
    billing_interval_count,
    is_published,
    is_active,
    is_enterprise,
    badge_text
)
SELECT
    'CREATOR_QUARTERLY',
    'Creator Quarterly',
    'Solo-account Instagram DM automation billed every 3 months.',
    49900,
    NULL,
    'INR',
    'MONTH',
    3,
    TRUE,
    TRUE,
    FALSE,
    'Save ~16%'
WHERE NOT EXISTS (
    SELECT 1 FROM subscription_plans WHERE code = 'CREATOR_QUARTERLY' OR name = 'Creator Quarterly'
);

INSERT INTO subscription_plans (
    code,
    name,
    description,
    price_minor,
    reference_price_minor,
    currency,
    billing_interval,
    billing_interval_count,
    is_published,
    is_active,
    is_enterprise,
    badge_text
)
SELECT
    'CREATOR_YEARLY',
    'Creator Yearly',
    'Solo-account Instagram DM automation billed annually.',
    179900,
    NULL,
    'INR',
    'MONTH',
    12,
    TRUE,
    TRUE,
    FALSE,
    'Save ~25%'
WHERE NOT EXISTS (
    SELECT 1 FROM subscription_plans WHERE code = 'CREATOR_YEARLY' OR name = 'Creator Yearly'
);

INSERT INTO subscription_plans (
    code,
    name,
    description,
    price_minor,
    reference_price_minor,
    currency,
    billing_interval,
    billing_interval_count,
    is_published,
    is_active,
    is_enterprise,
    badge_text,
    enterprise_limits
)
SELECT
    'ENTERPRISE',
    'Agency / Enterprise',
    'Custom multi-account automation, team access, and priority support.',
    0,
    NULL,
    'INR',
    'MONTH',
    1,
    TRUE,
    TRUE,
    TRUE,
    NULL,
    'Multi-account management, Team access, Priority support, Custom limits'
WHERE NOT EXISTS (
    SELECT 1 FROM subscription_plans WHERE code = 'ENTERPRISE' OR name = 'Agency / Enterprise'
);

INSERT INTO plan_entitlements (plan_id, entitlement_key, entitlement_type, boolean_value, numeric_value)
SELECT p.id, e.entitlement_key, e.entitlement_type, e.boolean_value, e.numeric_value
FROM subscription_plans p
JOIN (
    SELECT 'monthly_dm' AS entitlement_key, 'INTEGER' AS entitlement_type, NULL AS boolean_value, 100000000 AS numeric_value
    UNION ALL SELECT 'instagram_accounts', 'INTEGER', NULL, 1
    UNION ALL SELECT 'automation_rules', 'INTEGER', NULL, 1000
    UNION ALL SELECT 'keyword_matching', 'BOOLEAN', TRUE, NULL
    UNION ALL SELECT 'media_targeting', 'BOOLEAN', TRUE, NULL
    UNION ALL SELECT 'follow_gate', 'BOOLEAN', TRUE, NULL
    UNION ALL SELECT 'reply_variants', 'BOOLEAN', TRUE, NULL
    UNION ALL SELECT 'public_replies', 'BOOLEAN', TRUE, NULL
    UNION ALL SELECT 'dm_cards', 'BOOLEAN', TRUE, NULL
) e
WHERE p.code IN ('CREATOR_MONTHLY', 'CREATOR_QUARTERLY', 'CREATOR_YEARLY')
  AND NOT EXISTS (
      SELECT 1 FROM plan_entitlements pe
      WHERE pe.plan_id = p.id AND pe.entitlement_key = e.entitlement_key
  );

INSERT INTO plan_entitlements (plan_id, entitlement_key, entitlement_type, boolean_value, numeric_value)
SELECT p.id, e.entitlement_key, e.entitlement_type, e.boolean_value, e.numeric_value
FROM subscription_plans p
JOIN (
    SELECT 'monthly_dm' AS entitlement_key, 'INTEGER' AS entitlement_type, NULL AS boolean_value, 100000000 AS numeric_value
    UNION ALL SELECT 'instagram_accounts', 'INTEGER', NULL, 100
    UNION ALL SELECT 'automation_rules', 'INTEGER', NULL, 10000
    UNION ALL SELECT 'keyword_matching', 'BOOLEAN', TRUE, NULL
    UNION ALL SELECT 'media_targeting', 'BOOLEAN', TRUE, NULL
    UNION ALL SELECT 'follow_gate', 'BOOLEAN', TRUE, NULL
    UNION ALL SELECT 'reply_variants', 'BOOLEAN', TRUE, NULL
    UNION ALL SELECT 'public_replies', 'BOOLEAN', TRUE, NULL
    UNION ALL SELECT 'dm_cards', 'BOOLEAN', TRUE, NULL
) e
WHERE p.code = 'ENTERPRISE'
  AND NOT EXISTS (
      SELECT 1 FROM plan_entitlements pe
      WHERE pe.plan_id = p.id AND pe.entitlement_key = e.entitlement_key
  );
