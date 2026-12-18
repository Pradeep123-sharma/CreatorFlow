# PayU India Hosted Checkout Adapter

## Selected PayU protocol

This adapter targets PayU India's hosted checkout form endpoint (`POST
/_payment`) using merchant key/salt authentication. The current official
documentation calls out `api_version=19` and its version-19 request hash
formula; this is not a versioned REST endpoint. The adapter sends
`api_version=19` and computes the SHA-512 hash for the documented ordered
fields, with unused UDF/offer fields empty and `phone` included after them.
PayU's supplemental parameter reference currently says `api_version` must be
`7`, while the endpoint-specific reference documents the version-19 hash
formula. This documentation conflict must be resolved with PayU for the
merchant account before enabling checkout.

The merchant account's compatibility with this hosted-checkout API version,
its test/production key pair, supported payment modes, and account settings
must be confirmed with PayU before enabling the provider. No PayU credentials
or real HTTP calls were used in implementation or automated tests.

Official references:

- [PayU Hosted Checkout: Build Integration](https://docs.payu.in/docs/payu-hosted-checkout-build-integration)
- [PayU Generate Hash](https://docs.payu.in/docs/hashing-request-and-response)
- [PayU Hosted Checkout API Reference](https://docs.payu.in/reference/_payment_payu_hosted_checkout)
- [PayU Payment API Parameter Limits](https://docs.payu.in/reference/addl_info-payment-apis)
- [PayU Verify Payment API](https://docs.payu.in/reference/verify_payment_api)
- [PayU Hosted Checkout Go-Live Checklist](https://docs.payu.in/docs/payu-hosted-checkout-go-live-checklist)

## Supported flow and limits

- The application creates the payment transaction and entitlement snapshots
  before generating the form. It uses the stored merchant transaction ID and
  immutable price/currency snapshots; the client cannot supply an amount.
- PayU documents a 25-character maximum for `txnid`. New transaction IDs are
  generated from UUIDs as base-36 strings and validated against that limit.
- Supported currency is currently INR only. `amountMinor` is converted using
  INR's two decimal places (for example, 1234 minor units becomes `12.34`).
  Zero-value, non-INR, and malformed transactions are rejected.
- PayU requires a first name and phone number. The checkout request accepts
  these two values only for hosted-checkout form generation; account email is
  taken from the authenticated principal. Contact values are validated and are
  not persisted by the adapter.
- The API returns PayU's allowlisted hosted-checkout URL and form fields. The
  form contains the merchant key and request hash, but never the salt. The
  salt and hash are never logged.
- Checkout generation itself makes no PayU network call. The status-read path
  uses the server-side Verify Payment API, with bounded connect/read timeouts,
  TLS, no redirects, response transaction/amount checks, and sanitized errors.
- Verification results that disagree with the persisted status return a
  reconciliation error. No browser return or redirect is treated as payment
  proof, and no subscription is activated by this adapter.
- PayU cancel API behavior is intentionally unsupported. Recurring billing,
  refunds, payment callbacks/webhooks, reverse-response-hash handling, and
  subscription activation are not implemented.

## Configuration

Payments remain disabled unless `APP_PAYMENT_PROVIDER` is explicitly set.
`APP_PAYMENT_PROVIDER=PAYU` never falls back to MOCK. If any active-environment
credential, HTTPS callback URL, or valid timeout is missing, checkout fails
with service unavailable before creating a payment transaction.

| Environment variable | Purpose | Default |
| --- | --- | --- |
| `APP_PAYMENT_PROVIDER` | `DISABLED`, `MOCK`, or `PAYU` | `DISABLED` |
| `APP_PAYMENT_PAYU_ENVIRONMENT` | `TEST` or `PRODUCTION` | `TEST` |
| `APP_PAYMENT_PAYU_TEST_KEY` | Test merchant key | empty |
| `APP_PAYMENT_PAYU_TEST_SALT` | Test merchant salt | empty |
| `APP_PAYMENT_PAYU_PRODUCTION_KEY` | Production merchant key | empty |
| `APP_PAYMENT_PAYU_PRODUCTION_SALT` | Production merchant salt | empty |
| `APP_PAYMENT_PAYU_TEST_SUCCESS_URL` | HTTPS test `surl` | empty |
| `APP_PAYMENT_PAYU_TEST_FAILURE_URL` | HTTPS test `furl` | empty |
| `APP_PAYMENT_PAYU_PRODUCTION_SUCCESS_URL` | HTTPS production `surl` | empty |
| `APP_PAYMENT_PAYU_PRODUCTION_FAILURE_URL` | HTTPS production `furl` | empty |
| `APP_PAYMENT_PAYU_CONNECT_TIMEOUT` | HTTP connection timeout | `3s` |
| `APP_PAYMENT_PAYU_READ_TIMEOUT` | HTTP read timeout | `5s` |

Store key/salt values in the deployment's secret manager or protected
environment configuration. Do not put credentials in checked-in property files,
logs, browser code, or API responses. Success/failure URLs must be publicly
reachable HTTPS application endpoints before a real test transaction is made.

## When merchant credentials become available

1. Ask PayU to resolve the documentation difference (`api_version=7` in the
   supplemental reference versus the endpoint-specific version-19 hash
   formula) and confirm the merchant account's supported version, INR amount
   format, and verify-payment command.
2. Obtain test credentials from the PayU dashboard and configure the test key,
   salt, and publicly reachable HTTPS callback URLs in the secret store.
3. Keep `APP_PAYMENT_PROVIDER=DISABLED` until callback endpoints, reverse-hash
   verification, idempotent event processing, payment-status reconciliation,
   monitoring, and browser behavior are implemented and reviewed. The current
   app has no PayU callback processor.
4. Once those prerequisites are implemented, run sandbox success, failure,
   pending, abandonment, retry, and duplicate-callback scenarios using PayU's
   test environment. Confirm callback transaction ID and amount match the
   stored payment and independently verify the server-side Verify Payment
   response.
5. After sandbox sign-off and a production go-live review, configure the
   separate production key/salt and URLs and explicitly select
   `APP_PAYMENT_PAYU_ENVIRONMENT=PRODUCTION`. Keep mock payments disabled in
   production.

All automated adapter tests use synthetic credentials and `MockRestServiceServer`;
they do not call PayU.
