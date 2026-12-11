import { getCsrfToken } from './authService'
import { fetchJson } from './http'

const rulesUrl = '/api/automation/rules'

function rulePayload(rule) {
  return {
    name: rule.name,
    keyword: rule.keyword,
    matchType: rule.matchType,
    mediaId: rule.mediaId || null,
    replyMessage: rule.replyMessage,
    active: rule.active,
    priority: rule.priority,
  }
}

async function csrfHeaders() {
  const csrf = await getCsrfToken()
  return {
    'Content-Type': 'application/json',
    [csrf.headerName]: csrf.token,
  }
}

export function fetchAutomationRules(accountId) {
  const url = accountId
    ? `${rulesUrl}/account/${encodeURIComponent(accountId)}`
    : rulesUrl
  return fetchJson(url, { cache: 'no-store' })
}

export function fetchAutomationRule(ruleId) {
  return fetchJson(`${rulesUrl}/${encodeURIComponent(ruleId)}`, {
    cache: 'no-store',
  })
}

export async function createAutomationRule(rule) {
  const headers = await csrfHeaders()
  return fetchJson(rulesUrl, {
    method: 'POST',
    headers,
    body: JSON.stringify({
      instagramAccountId: rule.instagramAccountId,
      ...rulePayload(rule),
    }),
  })
}

export async function updateAutomationRule(ruleId, rule) {
  const headers = await csrfHeaders()
  return fetchJson(`${rulesUrl}/${encodeURIComponent(ruleId)}`, {
    method: 'PUT',
    headers,
    body: JSON.stringify(rulePayload(rule)),
  })
}

export async function setAutomationRuleActive(ruleId, active) {
  const headers = await csrfHeaders()
  return fetchJson(`${rulesUrl}/${encodeURIComponent(ruleId)}/active`, {
    method: 'PATCH',
    headers,
    body: JSON.stringify({ active }),
  })
}

export async function deleteAutomationRule(ruleId) {
  const headers = await csrfHeaders()
  return fetchJson(`${rulesUrl}/${encodeURIComponent(ruleId)}`, {
    method: 'DELETE',
    headers,
  })
}
