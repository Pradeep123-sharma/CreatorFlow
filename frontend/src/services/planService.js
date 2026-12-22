import { fetchJson, fetchJsonWithCsrf } from './http'

export function getPublishedPlans() {
  return fetchJson('/api/plans', { cache: 'no-store' })
}

export function getAdminPlans() {
  return fetchJson('/api/admin/plans', { cache: 'no-store' })
}

export function getAdminPlan(planId) {
  return fetchJson(`/api/admin/plans/${planId}`, { cache: 'no-store' })
}

export function createAdminPlan(payload) {
  return fetchJsonWithCsrf('/api/admin/plans', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  })
}

export function updateAdminPlan(planId, payload) {
  return fetchJsonWithCsrf(`/api/admin/plans/${planId}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  })
}

export function updateAdminPlanEntitlements(planId, entitlements) {
  return fetchJsonWithCsrf(`/api/admin/plans/${planId}/entitlements`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ entitlements }),
  })
}

export function publishAdminPlan(planId) {
  return fetchJsonWithCsrf(`/api/admin/plans/${planId}/publish`, { method: 'POST' })
}

export function unpublishAdminPlan(planId) {
  return fetchJsonWithCsrf(`/api/admin/plans/${planId}/unpublish`, { method: 'POST' })
}

export function activateAdminPlan(planId) {
  return fetchJsonWithCsrf(`/api/admin/plans/${planId}/activate`, { method: 'POST' })
}

export function deactivateAdminPlan(planId) {
  return fetchJsonWithCsrf(`/api/admin/plans/${planId}/deactivate`, { method: 'POST' })
}

export function setDefaultAdminPlan(planId) {
  return fetchJsonWithCsrf(`/api/admin/plans/${planId}/default`, { method: 'POST' })
}

export function clearDefaultAdminPlan(planId) {
  return fetchJsonWithCsrf(`/api/admin/plans/${planId}/default`, { method: 'DELETE' })
}

export function deleteAdminPlan(planId) {
  return fetchJsonWithCsrf(`/api/admin/plans/${planId}`, { method: 'DELETE' })
}
