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
      <main className="paper-grid flex min-h-screen items-center justify-center bg-[#F7F4EE] px-4 text-zinc-700">
        <div className="flex items-center gap-3 rounded-2xl border border-zinc-200/80 bg-[#FAF9F6] px-5 py-4 text-sm font-medium shadow-sm">
          <LoaderCircle className="h-5 w-5 animate-spin text-emerald-700" />
          Checking administrator access…
        </div>
      </main>
    )
  }
  if (status === 'error') {
    return (
      <main className="paper-grid flex min-h-screen items-center justify-center bg-[#F7F4EE] px-4">
        <div className="rounded-3xl border border-red-200 bg-[#FAF9F6] p-8 text-center shadow-[0_24px_70px_rgba(24,24,27,0.09)]">
          <h1 className="text-lg font-bold text-zinc-950">Unable to verify admin access</h1>
          <button type="button" onClick={() => window.location.reload()} className="mt-4 rounded-lg bg-zinc-900 px-4 py-2 text-sm font-semibold text-white">Retry</button>
        </div>
      </main>
    )
  }
  return children
}
