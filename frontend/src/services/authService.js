import { fetchJson } from './http'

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
  await fetchJson('/api/auth/register', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      [csrf.headerName]: csrf.token,
    },
    body: JSON.stringify({ email, password }),
  })
}

export async function signIn(email, password, csrf) {
  const formData = new URLSearchParams({
    username: email.trim().toLowerCase(),
    password,
    [csrf.parameterName]: csrf.token,
  })
  const result = await fetchJson('/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: formData,
  })

  if (!result.authenticated) {
    throw new Error('Unable to sign in. Please check your email and password.')
  }
}

export async function signOut() {
  const csrf = await getCsrfToken()
  await fetchJson('/logout', {
    method: 'POST',
    headers: {
      'X-Requested-With': 'XMLHttpRequest',
      [csrf.headerName]: csrf.token,
    },
  })
}
