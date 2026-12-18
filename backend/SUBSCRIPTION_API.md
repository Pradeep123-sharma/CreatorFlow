# Subscription plan API

All responses use DTOs; JPA entities are not serialized.

## Endpoints

| Method | Path | Access | Purpose |
|---|---|---|---|
| GET | `/api/admin/plans` | Active admin | List plans, including drafts |
| POST | `/api/admin/plans` | Active admin + CSRF | Create unpublished draft |
| GET | `/api/admin/plans/{planId}` | Active admin | View plan and entitlements |
| PUT | `/api/admin/plans/{planId}` | Active admin + CSRF | Update unpublished plan metadata/billing |
| PUT | `/api/admin/plans/{planId}/entitlements` | Active admin + CSRF | Replace draft entitlements |
| POST | `/api/admin/plans/{planId}/publish` | Active admin + CSRF | Validate and publish |
| POST | `/api/admin/plans/{planId}/unpublish` | Active admin + CSRF | Hide from public catalog |
| DELETE | `/api/admin/plans/{planId}` | Active admin + CSRF | Delete an unpublished, unreferenced draft |
| GET | `/api/plans` | Public | List published plans only |
| GET | `/api/subscriptions/me` | Authenticated user | Current subscription snapshot and entitlements |
| GET | `/api/subscriptions/me/usage` | Authenticated user | Current monthly DM quota counters |

Admin requests are checked against the database for the current ADMIN role and non-suspended status, in addition to the Spring Security role check. Admin changes are recorded in `admin_audit_logs`. State-changing requests retain the application's CSRF protection.

## HTTP behavior

Successful requests return `200 OK`, except draft creation (`201 Created`) and draft deletion (`204 No Content`). Unauthenticated requests return `401`; an authenticated non-admin or suspended admin receives `403`. Missing/invalid CSRF tokens on state-changing requests are rejected with `403`.

Invalid metadata or entitlement payloads return `400`; unknown plan IDs return `404`; duplicate names, editing published plans, incomplete publication, and operations disallowed by subscription history return `409`. Error responses use the application's JSON error shape, for example `{"message":"..."}`. Responses are marked `Cache-Control: no-store`.

Plan listing endpoints return JSON arrays. `PUT /api/admin/plans/{planId}` replaces the plan metadata and billing fields in the request; `PUT /api/admin/plans/{planId}/entitlements` replaces the draft's full entitlement set. Entitlement entries use `type` values `INTEGER` or `BOOLEAN`, with only the matching `numericValue` or `booleanValue` populated. Plan names are limited to 100 characters and descriptions to 2,000 characters.

## Plan configuration rules

Plan names are unique. Prices are nonnegative integer minor units and currency must be a recognized uppercase ISO currency code. Billing intervals are `DAY`, `WEEK`, `MONTH`, or `YEAR`, with a positive interval count. New plans are always unpublished.

The entitlement allowlist maps existing CreatorFlow features to expected types:

| Key | Type | Existing functionality |
|---|---|---|
| `monthly_dm` | `INTEGER` | Monthly DM usage |
| `instagram_accounts` | `INTEGER` | Connected Instagram accounts |
| `automation_rules` | `INTEGER` | Automation rules |
| `keyword_matching` | `BOOLEAN` | Comment keyword matching |
| `media_targeting` | `BOOLEAN` | Media-specific rule targeting |
| `follow_gate` | `BOOLEAN` | Follow-gate flow |
| `reply_variants` | `BOOLEAN` | Reply variants |
| `public_replies` | `BOOLEAN` | Public comment replies |
| `dm_cards` | `BOOLEAN` | DM cards |

Numeric values must be nonnegative; boolean entries must contain only a boolean value. Publishing requires exactly one valid entitlement for every allowlisted key. This makes absence distinct from an unlimited/default entitlement.

Published plans must be unpublished before editing metadata or billing terms. Entitlements can only be edited while unpublished and before any subscription (including history) references the plan. This avoids changing existing subscribers' feature permissions without a versioning/migration policy. Existing subscription price and billing interval snapshots are not modified when plan metadata changes. A plan cannot be deleted while published or referenced by subscription history.

Unpublishing removes the plan from the public catalog and prevents new assignments; it does not cancel or alter existing subscriptions.

## Example requests and responses

Example values are for local API testing only; they are not recommended commercial terms or seeded defaults.

Create a draft:

```http
POST /api/admin/plans
Content-Type: application/json
X-CSRF-TOKEN: <csrf-token>
```

```json
{
  "name": "local-draft-example",
  "description": "Local API test only",
  "priceMinor": 0,
  "currency": "USD",
  "billingInterval": "MONTH",
  "billingIntervalCount": 1
}
```

Replace entitlements. The sample grants no quota and disables optional features:

```http
PUT /api/admin/plans/123/entitlements
Content-Type: application/json
X-CSRF-TOKEN: <csrf-token>
```

```json
{
  "entitlements": [
    {"key": "monthly_dm", "type": "INTEGER", "numericValue": 0},
    {"key": "instagram_accounts", "type": "INTEGER", "numericValue": 0},
    {"key": "automation_rules", "type": "INTEGER", "numericValue": 0},
    {"key": "keyword_matching", "type": "BOOLEAN", "booleanValue": false},
    {"key": "media_targeting", "type": "BOOLEAN", "booleanValue": false},
    {"key": "follow_gate", "type": "BOOLEAN", "booleanValue": false},
    {"key": "reply_variants", "type": "BOOLEAN", "booleanValue": false},
    {"key": "public_replies", "type": "BOOLEAN", "booleanValue": false},
    {"key": "dm_cards", "type": "BOOLEAN", "booleanValue": false}
  ]
}
```

Plan response:

```json
{
  "id": 123,
  "name": "local-draft-example",
  "description": "Local API test only",
  "priceMinor": 0,
  "currency": "USD",
  "billingInterval": "MONTH",
  "billingIntervalCount": 1,
  "published": false,
  "entitlements": []
}
```

Current subscription response when none is active:

```json
{
  "status": "NO_ACTIVE_SUBSCRIPTION",
  "subscription": null,
  "entitlements": []
}
```

Example response with an active subscription; price and interval come from the subscription's stored snapshot:

```json
{
  "status": "AVAILABLE",
  "subscription": {
    "id": 321,
    "planId": 123,
    "planName": "local-draft-example",
    "priceMinor": 1299,
    "currency": "USD",
    "billingInterval": "MONTH",
    "billingIntervalCount": 1,
    "status": "ACTIVE",
    "startsAt": "2026-12-01T00:00:00Z",
    "expiresAt": "2027-01-01T00:00:00Z"
  },
  "entitlements": [
    {"key": "monthly_dm", "type": "INTEGER", "booleanValue": null, "numericValue": 50}
  ]
}
```

Current usage response when a numeric monthly limit exists:

```json
{
  "status": "AVAILABLE",
  "usageMonth": "2026-12",
  "limit": 50,
  "used": 0,
  "reserved": 0,
  "remaining": 50
}
```

Usage `status` is `AVAILABLE`, `NO_ACTIVE_SUBSCRIPTION`, `MISSING_ENTITLEMENT`, or `TYPE_MISMATCH`. If the result is not `AVAILABLE`, usage fields are JSON `null`. `remaining` is clamped to zero and calculated as `max(0, limit - used - reserved)`. An expired subscription is treated as `NO_ACTIVE_SUBSCRIPTION`.

## Postman smoke-test steps

1. Set `baseUrl` to the backend origin and enable a cookie jar.
2. Log in using the existing `POST /login` form flow with an active admin account; retain the session cookie.
3. Call `GET /api/auth/csrf` with the same session and retain its response `token` and `headerName` (`X-CSRF-TOKEN`). Send that header/value on every POST, PUT, or DELETE; keep the authenticated session cookie as well.
4. Create a draft, replace its entitlements, then call publish. Confirm the response changes `published` to `true`.
5. Call unauthenticated `GET /api/plans`; confirm the published plan appears. Create another draft and confirm it is absent.
6. With a normal authenticated user cookie, call both `/api/subscriptions/me` endpoints. Confirm response identity follows that session even if a `userId` query parameter is supplied.
7. Verify unauthenticated and non-admin requests to `/api/admin/plans` are rejected, admin mutations without CSRF are rejected, and an admin suspended after login receives 403 on plan-management operations.
8. Unpublish before editing. Confirm incomplete plans cannot publish, and a plan referenced by subscription history cannot have entitlements replaced or be deleted.

These APIs manage configuration and expose existing subscription/usage data only. They do not assign plans, process payments, or activate quota enforcement in automation flows.
