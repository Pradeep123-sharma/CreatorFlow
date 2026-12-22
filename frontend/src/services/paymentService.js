import { fetchJson, fetchJsonWithCsrf } from './http'

export function createCheckout({ planId, firstName, phone }) {
  const idempotencyKey = globalThis.crypto?.randomUUID?.()
    || `checkout-${Date.now()}-${Math.random().toString(36).slice(2)}`
  return fetchJsonWithCsrf('/api/payments/checkout', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ planId, idempotencyKey, firstName, phone }),
  })
}

export function getPendingCheckout() {
  return fetchJson('/api/payments/pending', { cache: 'no-store' })
}

export function getPaymentHistory({ page = 0, size = 10 } = {}) {
  const query = new URLSearchParams({ page: String(page), size: String(size) })
  return fetchJson(`/api/payments/history?${query}`, { cache: 'no-store' })
}

export function getPaymentStatus(merchantTransactionId) {
  return fetchJson(`/api/payments/${encodeURIComponent(merchantTransactionId)}`, {
    cache: 'no-store',
  })
}

export function cancelPendingCheckout(merchantTransactionId) {
  return fetchJsonWithCsrf(`/api/payments/${encodeURIComponent(merchantTransactionId)}/cancel`, {
    method: 'POST',
  })
}
