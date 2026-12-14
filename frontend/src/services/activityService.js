import { fetchJson } from './http'

export function fetchActivityFeed({ sinceId, accountId, eventType, limit = 50 } = {}) {
  const query = new URLSearchParams({ limit: String(limit) })
  if (sinceId) query.set('sinceId', String(sinceId))
  if (accountId) query.set('accountId', String(accountId))
  if (eventType) query.set('eventType', eventType)

  return fetchJson(`/api/activity?${query}`, { cache: 'no-store' })
}

export function getActivityStreamUrl({ accountId, eventType, limit = 30 } = {}) {
  const query = new URLSearchParams({ limit: String(limit) })
  if (accountId) query.set('accountId', String(accountId))
  if (eventType) query.set('eventType', eventType)

  return `/api/activity/stream?${query}`
}
