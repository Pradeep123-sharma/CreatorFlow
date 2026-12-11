import { fetchJson } from './http'

export function fetchDeliveryHistory({
  page = 0,
  size = 20,
  status,
  accountId,
  search,
} = {}) {
  const query = new URLSearchParams({
    page: String(page),
    size: String(size),
  })
  if (status) query.set('status', status)
  if (accountId) query.set('accountId', String(accountId))
  if (search?.trim()) query.set('search', search.trim())

  return fetchJson(`/api/deliveries?${query.toString()}`, {
    cache: 'no-store',
  })
}
