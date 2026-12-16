import { fetchJson, fetchJsonWithCsrf } from './http'

const OAUTH_DESTINATION_KEY = 'creatorflow.instagram.oauthDestination'
let cachedInstagramStatus = null

export async function fetchInstagramStatus() {
  if (cachedInstagramStatus) {
    const status = cachedInstagramStatus
    cachedInstagramStatus = null
    return status
  }
  return fetchJson('/api/instagram/status', { cache: 'no-store' })
}

export function cacheInstagramStatus(status) {
  cachedInstagramStatus = status
}

export function beginInstagramOAuth(destination = '/dashboard') {
  const safeDestination = destination.startsWith('/dashboard')
    ? destination
    : '/dashboard'
  window.sessionStorage.setItem(OAUTH_DESTINATION_KEY, safeDestination)
  window.location.assign('/api/instagram/connect')
}

export function takeInstagramOAuthDestination() {
  const destination = window.sessionStorage.getItem(OAUTH_DESTINATION_KEY)
  window.sessionStorage.removeItem(OAUTH_DESTINATION_KEY)
  return destination === '/dashboard' || destination?.startsWith('/dashboard/')
    ? destination
    : '/dashboard'
}

export function clearInstagramOAuthDestination() {
  window.sessionStorage.removeItem(OAUTH_DESTINATION_KEY)
}

export async function disconnectInstagramAccount(accountId) {
  await fetchJsonWithCsrf(`/api/instagram/accounts/${encodeURIComponent(accountId)}`, {
    method: 'DELETE',
  })
}

export function verifyInstagramAccount(igUserId) {
  const query = new URLSearchParams({ igUserId })
  return fetchJson(`/api/instagram/verify?${query.toString()}`, {
    cache: 'no-store',
  })
}
