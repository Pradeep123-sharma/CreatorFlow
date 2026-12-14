import { fetchJson } from './http'

const pageSize = 12

export function fetchInstagramContent({
  accountId,
  type,
  after,
  refresh = false,
} = {}) {
  if (!accountId) {
    throw new Error('Choose an Instagram account to load its content.')
  }

  const contentType = type === 'REEL' ? 'reels' : 'posts'
  const query = new URLSearchParams({ limit: String(pageSize) })
  if (after) query.set('after', after)
  if (refresh) query.set('refresh', 'true')

  return fetchJson(
    `/api/instagram/accounts/${encodeURIComponent(accountId)}/${contentType}?${query}`,
    { cache: 'no-store' },
  )
}

export function getInstagramThumbnailUrl(accountId, mediaId) {
  return `/api/instagram/accounts/${encodeURIComponent(accountId)}/media/${encodeURIComponent(mediaId)}/thumbnail`
}
