import { useEffect, useRef } from 'react'
import { LoaderCircle } from 'lucide-react'
import { takeInstagramOAuthDestination } from '../services/instagramService'

function getCallbackUrl(destination, params) {
  const query = new URLSearchParams(params)
  return `${destination}?${query.toString()}`
}

export function InstagramOAuthCallback() {
  const processed = useRef(false)

  useEffect(() => {
    if (processed.current) return
    processed.current = true

    const callback = new URLSearchParams(window.location.search)
    const result = callback.get('oauth')
    const destination = takeInstagramOAuthDestination()

    if (result !== 'success') {
      const reason = callback.get('reason') || 'connection_failed'
      window.location.replace(getCallbackUrl(destination, { oauth: 'error', reason }))
      return
    }

    const callbackUsernames = callback.get('username')
    window.location.replace(getCallbackUrl(destination, {
      oauth: 'success',
      ...(callbackUsernames ? { username: callbackUsernames } : {}),
    }))
  }, [])

  return (
    <main role="status" className="flex min-h-screen items-center justify-center bg-[#F7F4EE] px-4 text-zinc-700">
      <div className="flex items-center gap-3 rounded-2xl border border-zinc-200 bg-white px-5 py-4 shadow-sm">
        <LoaderCircle className="h-5 w-5 animate-spin text-emerald-700" />
        <span className="text-sm font-medium">Returning to your workspace…</span>
      </div>
    </main>
  )
}
