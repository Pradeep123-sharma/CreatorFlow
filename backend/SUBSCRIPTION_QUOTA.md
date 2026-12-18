# Subscription quota accounting

## Schema and ownership

V20 adds two tables without changing `monthly_dm_usage`:

- `monthly_user_dm_usage` stores one durable counter per user and Asia/Kolkata calendar month. `used_count` is confirmed usage and `reserved_count` is work that may still deliver.
- `delivery_quota_reservations` stores one lifecycle record per webhook event. The event ID is the stable idempotency key; `latest_delivery_id` follows delivery rows recreated for retries. Reservations refer to the user, not an Instagram account, webhook event, or delivery row, so account deletion and delivery/event retention do not erase quota history.

The existing per-Instagram-account monthly report remains unchanged. This aggregate is separate and is not yet connected to the live automation send path, so V20 does not enforce paid limits or change user access.

## Reservation lifecycle

1. A caller requests a reservation with the user, stable webhook event ID, delivery ID, and numeric entitlement key. The service reads the active plan's limit; there is no default for missing subscriptions or entitlements.
2. The service locks the user row before creating a month counter, serializing first-time counter creation for that user. It then creates/locks the reservation and atomically increments `reserved_count` only when `used_count + reserved_count` is below the configured limit. Database uniqueness and the conditional counter update protect retries and concurrent workers.
3. A confirmed successful delivery moves one unit from reserved to used. A definitive failure or skip decrements reserved. Repeating a completed operation is idempotent.
4. An uncertain provider outcome becomes `UNKNOWN` and remains reserved. Rate-limit delivery rows may be removed for retry without releasing the event's reservation; a retry updates the latest delivery ID and does not reserve a second unit.

Reservations stay in the month in which the event was first reserved, even if a retry or reconciliation happens after the month changes. A delayed result can therefore update the prior month's counter. `getUsage` reports only the current Asia/Kolkata month.

A retry for an already `RESERVED` or `UNKNOWN` event reuses its existing reservation without checking the subscription again. This lets previously admitted work finish after plan expiry; confirm that policy before wiring reservations into the send path.

## Unknown outcomes and reconciliation

Never release an `UNKNOWN` reservation based only on elapsed time. Reconciliation must compare the provider's delivery result and available delivery/event logs:

- Confirmed sent: commit the reservation.
- Definitively not delivered: release it.
- Still ambiguous: leave it reserved and escalate for explicit adjudication.

An operational reconciliation process should list `UNKNOWN` (and unexpectedly lingering `PENDING`) reservations, inspect the stable webhook event ID and latest delivery ID, record the evidence and decision, then invoke the matching commit/release operation. For example:

```sql
SELECT webhook_event_id, latest_delivery_id, user_id, usage_month, status, updated_at
FROM delivery_quota_reservations
WHERE status IN ('UNKNOWN', 'PENDING')
ORDER BY updated_at ASC;
```

Do not delete reservation rows as routine delivery retention; they are the durable idempotency and audit record.

The current data-retention defaults remove terminal delivery rows after 90 days and terminal webhook events after 30 days. `UNKNOWN` delivery rows are not covered by the current terminal-delivery cleanup query; nevertheless, reconcile unresolved outcomes promptly and do not assume future retention policy will preserve supporting evidence.

## Before enabling commercial enforcement

1. Agree on the canonical monthly baseline and reconciliation date.
2. Aggregate existing `monthly_dm_usage` sent counts by user and month into the new user-level counters, without changing that table or its reporting behavior.
3. Investigate deleted-account gaps from retained sent-delivery evidence where available. Do not add delivery counts on top of existing account usage without event-level deduplication; delivery retention is limited and may not recover older deleted-account usage.
4. Review and approve the resulting counters and unresolved cases before enabling any send-path reservation.
5. In a separate change, wire reservation before the billable send and ensure every terminal delivery path commits or releases it. Keep ambiguous outcomes reserved and provide an operational reconciliation runbook. The existing follow-gate flow has a distinct `AWAITING_FOLLOW` transition and does not increment legacy sent usage at that point; decide whether that prompt is quota-bearing and release any reservation when an uncompleted gate expires.

Until that reconciliation and send-path integration are complete, the new counters are not a complete historical usage baseline and must not be used to deny existing users.

## Validation

Run fast service/status tests:

```powershell
cd backend
.\mvnw.cmd "-Dtest=UsageQuotaServiceTest,MessageDeliveryStatusServiceTest" test
```

Run MySQL integration coverage against the dedicated `auto_dm_test` database:

```powershell
cd backend
$env:TEST_DB_PASSWORD = "<test database password>"
.\mvnw.cmd "-Dtest=UsageQuotaServiceIntegrationTest" test
```

The integration test checks the database catalog is `auto_dm_test` before inserting test data.
