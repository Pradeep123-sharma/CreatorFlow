import { ApiError, fetchJson, fetchJsonWithCsrf } from './http'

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

export async function registerAccount(email, password, csrf) {
  await fetchJsonWithCsrf('/api/auth/register', {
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
