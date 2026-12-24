import { fetchJson, fetchJsonWithCsrf } from './http'

const accountUrl = '/api/account'
export const ACCOUNT_PROFILE_UPDATED_EVENT = 'creatorflow:account-profile-updated'

export function getAccountProfile() {
  return fetchJson(`${accountUrl}/profile`, { cache: 'no-store' })
}

export function updateAccountProfile(fullName) {
  return fetchJsonWithCsrf(`${accountUrl}/profile`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ fullName }),
  })
}

export function requestEmailChange(newEmail, currentPassword) {
  return fetchJsonWithCsrf(`${accountUrl}/email/change`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ newEmail, currentPassword }),
  })
}

export function confirmEmailChange(token) {
  return fetchJsonWithCsrf(`${accountUrl}/email/confirm`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ token }),
  })
}

export function changeAccountPassword(currentPassword, newPassword) {
  return fetchJsonWithCsrf(`${accountUrl}/password`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ currentPassword, newPassword }),
  })
}

export function getAccountSessions() {
  return fetchJson(`${accountUrl}/sessions`, { cache: 'no-store' })
}

export function revokeAccountSession(sessionId) {
  return fetchJsonWithCsrf(`${accountUrl}/sessions/${encodeURIComponent(sessionId)}`, {
    method: 'DELETE',
  })
}

export function logoutAllAccountSessions() {
  return fetchJsonWithCsrf(`${accountUrl}/sessions/logout-all`, {
    method: 'POST',
  })
}

export function deleteAccount(currentPassword, confirmation) {
  return fetchJsonWithCsrf(`${accountUrl}/delete`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ currentPassword, confirmation }),
  })
}
