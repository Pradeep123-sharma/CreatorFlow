import { useEffect, useState } from 'react'
import { LoaderCircle, RefreshCw } from 'lucide-react'
import { getCurrentUser } from '../services/authService'
import { ApiError } from '../services/http'

export function ProtectedRoute({ children }) {
  const [status, setStatus] = useState('loading')
  const [error, setError] = useState('')
  const [retryCount, setRetryCount] = useState(0)

  useEffect(() => {
    let active = true

    getCurrentUser()
      .then(() => {
        if (active) setStatus('authorized')
      })
      .catch((requestError) => {
        if (!active) return
        if (requestError instanceof ApiError && requestError.status === 401) {
          const destination = `${window.location.pathname}${window.location.search}`
          const query = new URLSearchParams({ redirectTo: destination })
          window.location.assign(`/login?${query.toString()}`)
          return
        }
        setError(requestError.message)
        setStatus('error')
      })

    return () => {
      active = false
    }
  }, [retryCount])

  if (status === 'loading') {
    return (
      <main
        role="status"
        className="paper-grid flex min-h-screen items-center justify-center bg-[#F7F4EE] px-4 text-zinc-700"
      >
        <div className="flex items-center gap-3 rounded-2xl border border-zinc-200 bg-[#FAF9F6] px-5 py-4 shadow-sm">
          <LoaderCircle className="h-5 w-5 animate-spin text-emerald-700" />
          <span className="text-sm font-medium">Checking your session…</span>
        </div>
      </main>
    )
  }

  if (status === 'error') {
    return (
      <main className="paper-grid flex min-h-screen items-center justify-center bg-[#F7F4EE] px-4 py-10 text-zinc-900">
        <section
          role="alert"
          className="w-full max-w-lg rounded-3xl border border-zinc-200/80 bg-[#FAF9F6] p-8 text-center shadow-[0_24px_70px_rgba(24,24,27,0.09)] sm:p-10"
        >
          <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-amber-100 text-amber-800">
            <RefreshCw className="h-6 w-6" />
          </div>
          <h1 className="mt-6 font-editorial text-3xl text-zinc-950">
            We couldn’t verify your session
          </h1>
          <p className="mt-3 text-sm leading-6 text-zinc-600">{error}</p>
          <button
            type="button"
            onClick={() => {
              setError('')
              setStatus('loading')
              setRetryCount((count) => count + 1)
            }}
            className="mt-7 inline-flex items-center gap-2 rounded-full bg-zinc-900 px-6 py-3 text-sm font-semibold text-[#F7F4EE] transition hover:bg-zinc-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-700"
          >
            <RefreshCw className="h-4 w-4" />
            Try again
          </button>
        </section>
      </main>
    )
  }

  return children
}
