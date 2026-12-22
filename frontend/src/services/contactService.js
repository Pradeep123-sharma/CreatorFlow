import { fetchJsonWithCsrf } from './http'

export function submitContactInquiry(request) {
  return fetchJsonWithCsrf('/api/contact', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(request),
  })
}
