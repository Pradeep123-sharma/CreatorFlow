async function getResponseError(response) {
  try {
    const body = await response.json()
    return body.detail || body.message || body.title || 'Something went wrong.'
  } catch {
    return 'Something went wrong. Please try again.'
  }
}

export class ApiError extends Error {
  constructor(message, status) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

export async function fetchJson(url, options = {}) {
  const response = await fetch(url, {
    ...options,
    credentials: 'same-origin',
    headers: { Accept: 'application/json', ...options.headers },
  })

  if (!response.ok) {
    throw new ApiError(await getResponseError(response), response.status)
  }

  if (response.status === 204) return null
  return response.json()
}
