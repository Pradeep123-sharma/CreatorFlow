# Payment API (Task 7B)

These endpoints create a checkout record and expose payment status. A successful
mock payment is only a simulated payment result; it does not activate a
subscription. See [PAYU_HOSTED_CHECKOUT.md](./PAYU_HOSTED_CHECKOUT.md) for PayU
configuration and hosted-checkout behavior.

## Authentication and CSRF

All payment endpoints require the authenticated session cookie. The user is
derived from the session principal; requests cannot select another user.
Mutating requests require the existing CSRF token. Obtain it from
`GET /api/auth/csrf`, retain the session cookie, and send its `token` value in
the header named by the response's `headerName` field.

## Endpoints

### `POST /api/payments/checkout`

Creates a checkout for a published plan. The backend calculates the amount and
snapshots price, currency, billing terms, and entitlements from the database.
The idempotency key is scoped to the authenticated user. Repeating the same key
and plan returns the existing checkout; using that key for a different plan
returns `409 Conflict`.

Request:

```json
{
  "planId": 12,
  "idempotencyKey": "checkout-request-2026-001",
  "firstName": "Customer",
  "phone": "9999999999"
}
```

`firstName` and `phone` are optional for MOCK and required for PAYU. The user
email is always derived from the authenticated session. The client cannot
submit amount, currency, provider, or payment status.

Created response (`201 Created`; repeated request returns `200 OK`):

The plan name and monetary values below are illustrative response values, not
configured or recommended commercial terms.

```json
{
  "id": 381,
  "merchantTransactionId": "cfp-<server-generated-uuid>",
  "provider": "MOCK",
  "status": "PENDING",
  "amountMinor": 1299,
  "currency": "USD",
  "planName": "Example plan name",
  "priceMinorSnapshot": 1299,
  "currencySnapshot": "USD",
  "billingIntervalSnapshot": "MONTH",
  "billingIntervalCountSnapshot": 1,
  "createdAt": "2026-12-17T10:00:00Z",
  "completedAt": null,
  "checkoutUrl": null,
  "checkoutFields": {}
}
```

For PAYU, `checkoutUrl` and `checkoutFields` contain the server-generated
Hosted Checkout form action and POST fields, including the merchant key and
SHA-512 hash but never the merchant salt. The frontend must POST these fields to
that URL; it must not treat a browser redirect as proof of payment. For MOCK,
`checkoutUrl` is null and `checkoutFields` is empty.

Repeating a key for another plan returns `409`. A PayU retry must also reuse the
same `firstName` and `phone` to reproduce the original hosted form. A missing
or unpublished plan returns `404`; invalid checkout terms return `400`; an
unsupported second checkout or subscription history returns `409`. If payments
are disabled or the configured provider is unavailable, the endpoint returns
`503`.

### `GET /api/payments/{merchantTransactionId}`

Returns the payment status and immutable checkout snapshots for the current
user. A payment belonging to another user is reported as `404`. The response
uses the `PaymentResponse` shape shown above.

### Mock-only simulation endpoints

Available only when the app is running with an explicitly enabled `dev` or
`test` profile, `app.payment.provider=MOCK`, and
`app.payment.mock.enabled=true`. They are not registered in production:

- `POST /api/payments/mock/{merchantTransactionId}/success`
- `POST /api/payments/mock/{merchantTransactionId}/failure`
- `POST /api/payments/mock/{merchantTransactionId}/cancel`

Each returns the updated `PaymentResponse`. Only pending mock payments can be
simulated, and terminal results cannot be changed. These routes never activate
subscriptions.

## Postman test flow

1. Select the local `dev` or `test` environment and configure
   `app.payment.provider=MOCK` and `app.payment.mock.enabled=true`.
2. Log in using the existing authentication flow and preserve the session
   cookie.
3. Call `GET /api/auth/csrf`; preserve the returned token and send it as the
   configured CSRF request header on each `POST`.
4. Call `GET /api/plans` and select a published plan ID.
5. Post the checkout request above to `/api/payments/checkout`.
6. Copy the returned merchant transaction ID and call a single mock result
   endpoint.
7. Fetch `/api/payments/{merchantTransactionId}` to verify the result and
   snapshots. Repeat the checkout request with the same idempotency key to
   verify it returns the same payment.

No card data, gateway credentials, or client-supplied payment outcome is
accepted. The default provider is `DISABLED`; there is no automatic mock
fallback. Subscription activation, renewal, callback processing, and payment
reconciliation remain out of scope.
