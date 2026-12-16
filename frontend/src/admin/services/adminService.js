import { fetchJson, fetchJsonWithCsrf } from '../../services/http'

function query(params) {
  const searchParams = new URLSearchParams()
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '' && value !== 'ALL') {
      searchParams.set(key, value)
    }
  })
  return searchParams.toString()
}

export function getAdminOverview() {
  return fetchJson('/api/admin/overview', { cache: 'no-store' })
}

export function getAdminUsers(params) {
  return fetchJson(`/api/admin/users?${query(params)}`, { cache: 'no-store' })
}

export function updateAdminUserRole(userId, role) {
  return fetchJsonWithCsrf(`/api/admin/users/${userId}/role`, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ role }),
  })
}

export function updateAdminUserSuspension(userId, suspended, reason) {
  return fetchJsonWithCsrf(`/api/admin/users/${userId}/suspension`, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ suspended, reason }),
  })
}

export function verifyAdminUserEmail(userId) {
  return fetchJsonWithCsrf(`/api/admin/users/${userId}/verify-email`, {
    method: 'POST',
  })
}

export function getAdminInstagramAccounts(params) {
  return fetchJson(`/api/admin/instagram-accounts?${query(params)}`, { cache: 'no-store' })
}

export function getAdminDeliveries(params) {
  return fetchJson(`/api/admin/deliveries?${query(params)}`, { cache: 'no-store' })
}

export function getAdminWebhooks(params) {
  return fetchJson(`/api/admin/webhooks?${query(params)}`, { cache: 'no-store' })
}

export function retryAdminWebhook(eventId) {
  return fetchJsonWithCsrf(`/api/admin/webhooks/${eventId}/retry`, {
    method: 'POST',
  })
}

export function getAdminCompliance(params) {
  return fetchJson(`/api/admin/compliance?${query(params)}`, { cache: 'no-store' })
}

export function getAdminAuditLogs(params) {
  return fetchJson(`/api/admin/audit-logs?${query(params)}`, { cache: 'no-store' })
}
