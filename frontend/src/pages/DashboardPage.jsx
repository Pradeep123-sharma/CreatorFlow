import { useCallback, useEffect, useState } from 'react'
import {
  AlertCircle,
  ArrowUpRight,
  Camera,
  CheckCircle2,
  Clock3,
  LogOut,
  Plus,
  RefreshCw,
  ShieldCheck,
  Unplug,
} from 'lucide-react'
import { BrandLogo } from '../components/ui/BrandLogo'

async function getResponseError(response) {
  try {
    const body = await response.json()
    return body.detail || body.message || body.title || 'Something went wrong.'
  } catch {
    return 'Something went wrong. Please try again.'
  }
}

async function getCsrfToken() {
  const response = await fetch('/api/auth/csrf', {
    credentials: 'same-origin',
    headers: { Accept: 'application/json' },
  })

  if (!response.ok) {
    throw new Error('Unable to start a secure session. Please try again.')
  }

  const csrf = await response.json()
  if (!csrf.token || !csrf.headerName) {
    throw new Error('Unable to start a secure session. Please try again.')
  }

  return csrf
}

async function fetchAccountStatus() {
  const response = await fetch('/api/instagram/status', {
    credentials: 'same-origin',
    headers: { Accept: 'application/json' },
  })

  if (!response.ok) {
    throw new Error(await getResponseError(response))
  }

  return response.json()
}

function getOAuthNotice() {
  const query = new URLSearchParams(window.location.search)
  const oauth = query.get('oauth')

  if (oauth === 'success') {
    const username = query.get('username')
    return {
      type: 'success',
      message: username
        ? `Instagram account${username.includes(',') ? 's' : ''} connected: ${username
            .split(',')
            .map((name) => `@${name}`)
            .join(', ')}`
        : 'Your Instagram account is connected.',
    }
  }

  if (oauth !== 'error') {
    return null
  }

  const messages = {
    account_conflict:
      'This Instagram account is already connected to another workspace.',
    authorization_failed: 'Instagram authorization could not be completed.',
    cancelled: 'Instagram authorization was cancelled.',
    connection_failed: 'We could not connect Instagram. Please try again.',
    invalid_state:
      'Your connection attempt expired. Please start the Instagram connection again.',
    meta_api_error: 'Meta could not complete the request. Please try again.',
    no_accounts_found:
      'No Instagram Creator or Business account was found for this login.',
  }

  return {
    type: 'error',
    message:
      messages[query.get('reason')] ||
      'We could not connect Instagram. Please try again.',
  }
}

function formatExpiry(value, expired) {
  if (expired) {
    return 'Token expired'
  }
  if (!value) {
    return 'Expiry not provided'
  }

  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return 'Expiry unavailable'
  }

  return `Token expires ${date.toLocaleDateString()}`
}

export function DashboardPage() {
  const [user, setUser] = useState(null)
  const [accounts, setAccounts] = useState([])
  const [isLoading, setIsLoading] = useState(true)
  const [isRefreshing, setIsRefreshing] = useState(false)
  const [activeAccountId, setActiveAccountId] = useState(null)
  const [error, setError] = useState('')
  const [actionError, setActionError] = useState('')

  const refreshAccounts = useCallback(async () => {
    setIsRefreshing(true)
    setError('')
    try {
      const status = await fetchAccountStatus()
      setAccounts(status.accounts || [])
    } catch (refreshError) {
      setError(refreshError.message)
    } finally {
      setIsRefreshing(false)
    }
  }, [])

  useEffect(() => {
    let cancelled = false

    async function loadDashboard() {
      try {
        const [userResponse, statusResponse] = await Promise.all([
          fetch('/api/auth/me', {
            credentials: 'same-origin',
            headers: { Accept: 'application/json' },
          }),
          fetch('/api/instagram/status', {
            credentials: 'same-origin',
            headers: { Accept: 'application/json' },
          }),
        ])

        if (userResponse.status === 401 || statusResponse.status === 401) {
          window.location.assign('/login')
          return
        }

        if (!userResponse.ok) {
          throw new Error(await getResponseError(userResponse))
        }
        if (!statusResponse.ok) {
          throw new Error(await getResponseError(statusResponse))
        }

        const [profile, status] = await Promise.all([
          userResponse.json(),
          statusResponse.json(),
        ])
        if (!cancelled) {
          setUser(profile)
          setAccounts(status.accounts || [])
        }
      } catch (loadError) {
        if (!cancelled) {
          setError(loadError.message)
        }
      } finally {
        if (!cancelled) {
          setIsLoading(false)
        }
      }
    }

    loadDashboard()
    return () => {
      cancelled = true
    }
  }, [])

  const handleDisconnect = async (accountId) => {
    setActionError('')
    setActiveAccountId(accountId)

    try {
      const csrf = await getCsrfToken()
      const response = await fetch(`/api/instagram/accounts/${accountId}`, {
        method: 'DELETE',
        credentials: 'same-origin',
        headers: {
          Accept: 'application/json',
          [csrf.headerName]: csrf.token,
        },
      })

      if (!response.ok) {
        throw new Error(await getResponseError(response))
      }

      await refreshAccounts()
    } catch (disconnectError) {
      setActionError(disconnectError.message)
    } finally {
      setActiveAccountId(null)
    }
  }

  const handleLogout = async () => {
    setActionError('')
    try {
      const csrf = await getCsrfToken()
      const response = await fetch('/logout', {
        method: 'POST',
        credentials: 'same-origin',
        headers: {
          Accept: 'application/json',
          [csrf.headerName]: csrf.token,
        },
      })

      if (!response.ok) {
        throw new Error(await getResponseError(response))
      }

      window.location.assign('/login')
    } catch (logoutError) {
      setActionError(logoutError.message)
    }
  }

  const oauthNotice = getOAuthNotice()

  return (
    <main className="paper-grid min-h-screen bg-[#F7F4EE] px-4 py-8 text-zinc-900 sm:px-6 sm:py-10">
      <div className="mx-auto w-full max-w-6xl">
        <header className="flex items-center justify-between">
          <BrandLogo />
          <button
            type="button"
            onClick={handleLogout}
            className="inline-flex items-center gap-2 rounded-full border border-zinc-300 bg-white/70 px-4 py-2 text-sm font-semibold text-zinc-700 transition hover:border-zinc-400 hover:text-zinc-950"
          >
            <LogOut className="h-4 w-4" />
            Sign out
          </button>
        </header>

        <section className="mt-12 rounded-3xl border border-zinc-200/80 bg-[#FAF9F6] p-6 shadow-[0_24px_70px_rgba(24,24,27,0.07)] sm:mt-16 sm:p-10">
          <div className="flex flex-col justify-between gap-6 sm:flex-row sm:items-end">
            <div>
              <p className="text-xs font-semibold uppercase tracking-[0.16em] text-emerald-800">
                Your workspace
              </p>
              <h1 className="mt-2 font-editorial text-4xl text-zinc-950 sm:text-5xl">
                Instagram studio
              </h1>
              <p className="mt-3 text-sm text-zinc-600">
                {user ? `Signed in as ${user.email}` : 'Your connected accounts'}
              </p>
            </div>
            <a
              href="/api/instagram/connect"
              className="inline-flex items-center justify-center gap-2 rounded-full bg-zinc-900 px-5 py-3 text-sm font-semibold text-[#F7F4EE] transition hover:bg-zinc-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-700"
            >
              <Plus className="h-4 w-4" />
              Connect account
              <ArrowUpRight className="h-4 w-4" />
            </a>
          </div>

          {oauthNotice && (
            <div
              role={oauthNotice.type === 'error' ? 'alert' : 'status'}
              className={`mt-8 flex items-start gap-3 rounded-2xl border px-4 py-3 text-sm ${
                oauthNotice.type === 'success'
                  ? 'border-emerald-200 bg-emerald-50 text-emerald-900'
                  : 'border-red-200 bg-red-50 text-red-800'
              }`}
            >
              {oauthNotice.type === 'success' ? (
                <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0" />
              ) : (
                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
              )}
              <span>{oauthNotice.message}</span>
            </div>
          )}

          {actionError && (
            <p
              role="alert"
              className="mt-4 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800"
            >
              {actionError}
            </p>
          )}

          {error ? (
            <div
              role="alert"
              className="mt-8 rounded-2xl border border-red-200 bg-red-50 p-5 text-sm text-red-800"
            >
              <p>{error}</p>
              <button
                type="button"
                onClick={refreshAccounts}
                className="mt-3 inline-flex items-center gap-2 font-semibold underline underline-offset-4"
              >
                <RefreshCw className="h-3.5 w-3.5" />
                Try again
              </button>
            </div>
          ) : isLoading ? (
            <div className="mt-10 animate-pulse space-y-3">
              <div className="h-24 rounded-2xl bg-zinc-200/70" />
              <div className="h-24 rounded-2xl bg-zinc-200/50" />
            </div>
          ) : accounts.length > 0 ? (
            <div className="mt-10">
              <div className="mb-4 flex items-center justify-between">
                <h2 className="text-sm font-semibold text-zinc-800">
                  Connected accounts
                  <span className="ml-2 rounded-full bg-emerald-100 px-2.5 py-1 text-xs text-emerald-800">
                    {accounts.length}
                  </span>
                </h2>
                <button
                  type="button"
                  onClick={refreshAccounts}
                  disabled={isRefreshing}
                  aria-label="Refresh connected accounts"
                  className="rounded-full p-2 text-zinc-500 transition hover:bg-zinc-100 hover:text-zinc-900 disabled:opacity-50"
                >
                  <RefreshCw
                    className={`h-4 w-4 ${isRefreshing ? 'animate-spin' : ''}`}
                  />
                </button>
              </div>

              <ul className="space-y-3">
                {accounts.map((account) => (
                  <li
                    key={account.id}
                    className="flex flex-col gap-4 rounded-2xl border border-zinc-200 bg-white/80 p-5 sm:flex-row sm:items-center sm:justify-between"
                  >
                    <div className="flex items-center gap-4">
                      <span className="flex h-12 w-12 shrink-0 items-center justify-center rounded-2xl bg-gradient-to-br from-fuchsia-100 via-rose-100 to-amber-100 text-fuchsia-800">
                        <Camera className="h-6 w-6" />
                      </span>
                      <div>
                        <p className="font-semibold text-zinc-950">
                          @{account.username}
                        </p>
                        <p className="mt-1 flex items-center gap-1.5 text-xs text-zinc-500">
                          {account.tokenExpired ? (
                            <AlertCircle className="h-3.5 w-3.5 text-amber-700" />
                          ) : (
                            <Clock3 className="h-3.5 w-3.5" />
                          )}
                          {formatExpiry(account.tokenExpiresAt, account.tokenExpired)}
                        </p>
                      </div>
                    </div>
                    <button
                      type="button"
                      onClick={() => handleDisconnect(account.id)}
                      disabled={activeAccountId === account.id}
                      className="inline-flex items-center justify-center gap-2 self-start rounded-full border border-zinc-300 px-4 py-2 text-xs font-semibold text-zinc-700 transition hover:border-red-300 hover:bg-red-50 hover:text-red-800 disabled:cursor-wait disabled:opacity-60 sm:self-auto"
                    >
                      <Unplug className="h-3.5 w-3.5" />
                      {activeAccountId === account.id
                        ? 'Disconnecting…'
                        : 'Disconnect'}
                    </button>
                  </li>
                ))}
              </ul>

              <p className="mt-5 flex items-center gap-2 text-xs text-zinc-500">
                <ShieldCheck className="h-4 w-4 text-emerald-700" />
                Your Instagram password is never shared with Influexa.
              </p>
            </div>
          ) : (
            <div className="mt-10 rounded-2xl border border-dashed border-zinc-300 bg-white/50 px-5 py-10 text-center">
              <span className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-emerald-100 text-emerald-800">
                <Camera className="h-6 w-6" />
              </span>
              <h2 className="mt-4 font-editorial text-2xl text-zinc-950">
                No Instagram account yet
              </h2>
              <p className="mx-auto mt-2 max-w-md text-sm leading-6 text-zinc-600">
                Connect an Instagram Creator or Business account to get your
                workspace ready.
              </p>
              <a
                href="/api/instagram/connect"
                className="mt-6 inline-flex items-center gap-2 rounded-full bg-zinc-900 px-5 py-3 text-sm font-semibold text-[#F7F4EE] transition hover:bg-zinc-800"
              >
                Connect Instagram
                <ArrowUpRight className="h-4 w-4" />
              </a>
            </div>
          )}
        </section>
      </div>
    </main>
  )
}
