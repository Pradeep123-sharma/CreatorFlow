async function getResponseError(response) {
  try {
    const body = await response.json()
    return new ApiError(
      body.detail || body.message || body.title || 'Something went wrong.',
      response.status,
      body.code,
    )
  } catch (error) {
    if (error instanceof ApiError) return error
    return new ApiError('Something went wrong. Please try again.', response.status)
  }
}

export class ApiError extends Error {
  constructor(message, status, code) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
  }
}

export async function fetchJson(url, options = {}) {
  const response = await fetch(url, {
    ...options,
    credentials: 'same-origin',
    headers: { Accept: 'application/json', ...options.headers },
  })

  if (!response.ok) {
    throw await getResponseError(response)
  }

  if (response.status === 204) return null
  return response.json()
}

export async function fetchJsonWithCsrf(url, options = {}, initialToken) {
  const loadToken = async () => {
    const csrf = await fetchJson('/api/auth/csrf', { cache: 'no-store' })
    if (!csrf.token || !csrf.headerName) {
      throw new Error('Unable to start a secure session. Please try again.')
    }
    return csrf
  }
  const send = (csrf) => fetchJson(url, {
    ...options,
    headers: {
      ...options.headers,
      [csrf.headerName]: csrf.token,
    },
  })

  let csrf = initialToken || await loadToken()
  try {
    return await send(csrf)
  } catch (requestError) {
    if (!(requestError instanceof ApiError) || requestError.status !== 403) {
      throw requestError
    }
    csrf = await loadToken()
    return send(csrf)
  }
}
