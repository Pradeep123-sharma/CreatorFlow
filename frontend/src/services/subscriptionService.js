import { fetchJson } from './http'

export function getMySubscription() {
  return fetchJson('/api/subscriptions/me', { cache: 'no-store' })
}

export function getMySubscriptionUsage() {
  return fetchJson('/api/subscriptions/me/usage', { cache: 'no-store' })
}
