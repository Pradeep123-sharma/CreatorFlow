# Payment database foundation

V21 adds persistence only. It does not expose a checkout endpoint, call a payment provider, or activate subscriptions.

## Tables

- `payment_transactions` stores one merchant transaction, a user-scoped idempotency key, provider and status, provider transaction reference, timestamps, and references to the user, plan, and optional activated subscription. User and plan references use `ON DELETE RESTRICT`, so payment history is not removed with an Instagram account and cannot be orphaned by deleting its owner or plan. The optional subscription reference uses `ON DELETE SET NULL`.
- `payment_entitlement_snapshots` stores the entitlement key, type, and value captured for that transaction. These rows are separate from mutable `plan_entitlements`.
- `payment_events` stores provider event identifiers and verification/processing state. `(provider, provider_event_id)` is unique, so a provider event can only be recorded once. Raw provider payloads and payment credentials are not stored.

Amounts use integer minor units. `amount_minor` is the recorded checkout amount, while `price_minor_snapshot`, `currency_snapshot`, `plan_name_snapshot`, `billing_interval_snapshot`, and `billing_interval_count_snapshot` preserve the plan terms used to construct that payment. The original plan reference remains for traceability; later edits to the plan do not update these values.

## Concurrency and entitlement snapshots

When checkout creation is implemented, it must load the published plan under a database read lock and copy its metadata, price, billing terms, and entitlement rows into the payment transaction and `payment_entitlement_snapshots` in the same database transaction. `PlanManagementService` already takes a write lock on the plan row before updates, so the read/write lock serializes checkout snapshotting against plan edits. Provider I/O must happen after the database transaction has committed and use only the saved payment snapshots.

After payment verification, a future activation service must grant the entitlements from the payment snapshots, not re-read mutable plan entitlements. Existing `PlanManagementService` also rejects entitlement changes after a subscription references a plan. The payment persistence layer intentionally adds no activation or provider callback logic yet.

## State and operational limits

Payment statuses currently cover `CREATED`, `PENDING`, `SUCCEEDED`, `FAILED`, and `CANCELLED`; refund and recurring-payment states are not implemented. Events separately track verification (`PENDING`, `VERIFIED`, `REJECTED`) and processing (`RECEIVED`, `PROCESSING`, `PROCESSED`, `FAILED`). Event/transaction provider consistency and legal state transitions must be validated by the future provider integration service.

Use provider credentials only from secure runtime configuration when gateway integration is approved. Never persist card numbers, CVV, UPI PIN, provider secrets, or raw provider payloads. Integration tests assert that they connect only to `auto_dm_test`.
