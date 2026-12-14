import { fetchJson, fetchJsonWithCsrf } from './http'

export async function fetchInstagramStatus() {
  return fetchJson('/api/instagram/status')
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
