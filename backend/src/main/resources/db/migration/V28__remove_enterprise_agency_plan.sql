-- Remove the seeded Agency / Enterprise plan when unreferenced; otherwise unpublish and deactivate it.
UPDATE subscription_plans
SET is_published = FALSE,
    is_active = FALSE
WHERE code = 'ENTERPRISE' OR name = 'Agency / Enterprise';

DELETE FROM subscription_plans
WHERE (code = 'ENTERPRISE' OR name = 'Agency / Enterprise')
  AND NOT EXISTS (
      SELECT 1 FROM user_subscriptions us WHERE us.plan_id = subscription_plans.id
  )
  AND NOT EXISTS (
      SELECT 1 FROM payment_transactions pt WHERE pt.plan_id = subscription_plans.id
  );
