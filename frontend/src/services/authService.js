import { ApiError, fetchJson, fetchJsonWithCsrf } from './http'
import { cacheInstagramStatus, fetchInstagramStatus } from './instagramService'

export async function getCsrfToken() {
  const csrf = await fetchJson('/api/auth/csrf')
  if (!csrf.token || !csrf.headerName || !csrf.parameterName) {
    throw new Error('Unable to start a secure session. Please try again.')
  }

  return csrf
}

export async function getCurrentUser() {
  return fetchJson('/api/auth/me', { cache: 'no-store' })
}

export async function getPostAuthDestination() {
  const status = await fetchInstagramStatus()
  const hasConnectedAccounts = Array.isArray(status.accounts) && status.accounts.length > 0
  if (hasConnectedAccounts) cacheInstagramStatus(status)
  return hasConnectedAccounts ? '/dashboard' : '/connect-instagram'
}

export function navigateAfterAuthentication(path) {
  window.history.replaceState({ authenticated: true }, '', path)
  window.dispatchEvent(new PopStateEvent('popstate'))
}

export async function registerAccount(email, password, csrf) {
  return fetchJsonWithCsrf('/api/auth/register', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email, password }),
  }, csrf)
}

export async function signIn(email, password, csrf) {
  const send = (token) => fetchJson('/login', {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: new URLSearchParams({
        username: email.trim().toLowerCase(),
        password,
        [token.parameterName]: token.token,
      }),
    })
  let result
  try {
    result = await send(csrf)
  } catch (requestError) {
    if (!(requestError instanceof ApiError) || requestError.status !== 403) {
      throw requestError
    }
    result = await send(await getCsrfToken())
  }

  if (!result.authenticated) {
    throw new Error('Unable to sign in. Please check your email and password.')
  }
}

export async function signOut() {
  await fetchJsonWithCsrf('/logout', {
    method: 'POST',
    headers: {
      'X-Requested-With': 'XMLHttpRequest',
    },
  })
}

export async function resendVerificationEmail(email, csrf) {
  return fetchJsonWithCsrf('/api/auth/resend-verification', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email: email.trim().toLowerCase() }),
  }, csrf)
}

export async function verifyEmailToken(token, csrf) {
  return fetchJsonWithCsrf('/api/auth/verify-email', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ token }),
  }, csrf)
}

export async function forgotPassword(email, csrf) {
  return fetchJsonWithCsrf('/api/auth/forgot-password', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email: email.trim().toLowerCase() }),
  }, csrf)
}

export async function resetPassword(token, password, csrf) {
  return fetchJsonWithCsrf('/api/auth/reset-password', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ token, password }),
  }, csrf)
}
