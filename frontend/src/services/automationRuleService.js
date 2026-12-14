import { fetchJson, fetchJsonWithCsrf } from './http'

const rulesUrl = '/api/automation/rules'

function rulePayload(rule) {
  const keywords = rule.keywords || [{
    keyword: rule.keyword,
    matchType: rule.matchType,
  }]
  const replyVariants = rule.replyVariants || [{
    replyMessage: rule.replyMessage,
    weight: 1,
    position: 0,
    active: true,
  }]

  return {
    name: rule.name,
    keyword: keywords[0]?.keyword || rule.keyword || null,
    matchType: keywords[0]?.matchType || rule.matchType || null,
    keywords,
    mediaId: rule.mediaId || null,
    mediaIds: rule.mediaIds || (rule.mediaId ? [rule.mediaId] : []),
    replyMessage: rule.replyMessage || replyVariants[0]?.replyMessage || null,
    replyVariants,
    publicReplies: rule.publicReplies || [],
    dmCard: rule.dmCard || null,
    active: rule.active,
    priority: rule.priority,
    followGateEnabled: Boolean(rule.followGateEnabled),
    followGateMessage: rule.followGateEnabled ? rule.followGateMessage : null,
    followGateFollowButtonTitle: rule.followGateEnabled
      ? rule.followGateFollowButtonTitle
      : null,
    followGateDoneButtonTitle: rule.followGateEnabled
      ? rule.followGateDoneButtonTitle
      : null,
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
  return fetchJsonWithCsrf(rulesUrl, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      instagramAccountId: rule.instagramAccountId,
      ...rulePayload(rule),
    }),
  })
}

export async function updateAutomationRule(ruleId, rule) {
  return fetchJsonWithCsrf(`${rulesUrl}/${encodeURIComponent(ruleId)}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(rulePayload(rule)),
  })
}

export async function setAutomationRuleActive(ruleId, active) {
  return fetchJsonWithCsrf(`${rulesUrl}/${encodeURIComponent(ruleId)}/active`, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ active }),
  })
}

export async function deleteAutomationRule(ruleId) {
  return fetchJsonWithCsrf(`${rulesUrl}/${encodeURIComponent(ruleId)}`, {
    method: 'DELETE',
  })
}
