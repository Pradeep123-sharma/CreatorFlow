import { useEffect, useState } from 'react'
import { LoaderCircle } from 'lucide-react'
import { getCurrentUser } from '../../services/authService'
import { ApiError } from '../../services/http'

export function AdminRoute({ children }) {
  const [status, setStatus] = useState('loading')

  useEffect(() => {
    let active = true
    getCurrentUser()
      .then((user) => {
        if (!active) return
        if (user?.role === 'ADMIN') setStatus('authorized')
        else window.location.assign('/unauthorized')
      })
      .catch((error) => {
        if (!active) return
        if (error instanceof ApiError && error.status === 401) {
          window.location.assign('/admin/login')
        } else {
          setStatus('error')
        }
      })
    return () => { active = false }
  }, [])

  if (status === 'loading') {
    return (
      <main className="flex min-h-screen items-center justify-center bg-zinc-50 text-zinc-700">
        <LoaderCircle className="mr-3 h-5 w-5 animate-spin text-emerald-700" />
        Checking administrator access…
      </main>
    )
  }
  if (status === 'error') {
    return (
      <main className="flex min-h-screen items-center justify-center bg-zinc-50 px-4">
        <div className="rounded-2xl border border-red-200 bg-white p-6 text-center shadow-sm">
          <h1 className="text-lg font-bold text-zinc-950">Unable to verify admin access</h1>
          <button type="button" onClick={() => window.location.reload()} className="mt-4 rounded-lg bg-zinc-900 px-4 py-2 text-sm font-semibold text-white">Retry</button>
        </div>
      </main>
    )
  }
  return children
}
