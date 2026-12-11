import { getCsrfToken } from './authService'
import { fetchJson } from './http'

export async function fetchInstagramStatus() {
  return fetchJson('/api/instagram/status')
}

export async function disconnectInstagramAccount(accountId) {
  const csrf = await getCsrfToken()
  await fetchJson(`/api/instagram/accounts/${accountId}`, {
    method: 'DELETE',
    headers: { [csrf.headerName]: csrf.token },
  })
}

export function verifyInstagramAccount(igUserId) {
  const query = new URLSearchParams({ igUserId })
  return fetchJson(`/api/instagram/verify?${query.toString()}`, {
    cache: 'no-store',
  })
}
