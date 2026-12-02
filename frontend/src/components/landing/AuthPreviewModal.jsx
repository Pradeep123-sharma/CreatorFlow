import { useState } from 'react'
import { CheckCircle2, ShieldCheck, X } from 'lucide-react'
import { BrandLogo } from '../ui/BrandLogo'
import { Button } from '../ui/Button'

export function AuthPreviewModal({ modalState, onClose }) {
  const [handle, setHandle] = useState('')
  const [submitted, setSubmitted] = useState(false)

  if (!modalState.open) return null

  const isLogin = modalState.mode === 'login'

  const handleSubmit = (e) => {
    e.preventDefault()
    if (!handle.trim()) return
    setSubmitted(true)
  }

  const handleClose = () => {
    setSubmitted(false)
    setHandle('')
    onClose()
  }

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label={isLogin ? 'Log in to Influexa' : 'Connect Instagram to Influexa'}
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-zinc-950/50 backdrop-blur-xs"
    >
      <div className="w-full max-w-md rounded-3xl bg-[#F7F4EE] border border-zinc-200 shadow-2xl p-6 sm:p-8 relative animate-fade-up">
        <button
          type="button"
          aria-label="Close dialog"
          onClick={handleClose}
          className="absolute top-5 right-5 w-8 h-8 rounded-full bg-white border border-zinc-200 flex items-center justify-center text-zinc-600 hover:text-zinc-950"
        >
          <X className="w-4 h-4" />
        </button>

        <BrandLogo />

        {submitted ? (
          <div className="mt-6 space-y-4">
            <div className="w-11 h-11 rounded-2xl bg-emerald-100 text-emerald-700 flex items-center justify-center">
              <CheckCircle2 className="w-6 h-6" />
            </div>
            <h3 className="font-editorial text-3xl text-zinc-950">
              Ready for Meta OAuth
            </h3>
            <p className="text-sm text-zinc-600 leading-relaxed">
              Your workspace preview for{' '}
              <strong className="text-zinc-950">
                @{handle.replace(/^@/, '')}
              </strong>{' '}
              {modalState.plan ? `(${modalState.plan})` : ''} is staged. Connect
              your backend Meta Graph API OAuth endpoint here when ready.
            </p>
            <Button variant="primary" className="w-full" onClick={handleClose}>
              Back to Landing Page
            </Button>
          </div>
        ) : (
          <form onSubmit={handleSubmit} className="mt-6 space-y-4">
            <div>
              <h3 className="font-editorial text-3xl text-zinc-950">
                {isLogin
                  ? 'Welcome back to Studio'
                  : 'Connect your Instagram'}
              </h3>
              <p className="text-xs sm:text-sm text-zinc-600 mt-1">
                {modalState.plan
                  ? `Selected plan: ${modalState.plan}. `
                  : ''}
                Official Meta OAuth for Creator &amp; Business profiles.
              </p>
            </div>

            <div>
              <label
                htmlFor="ig-handle-input"
                className="block text-xs font-semibold text-zinc-700 mb-1.5"
              >
                Instagram Handle
              </label>
              <input
                id="ig-handle-input"
                type="text"
                required
                value={handle}
                onChange={(e) => setHandle(e.target.value)}
                placeholder="@your_studio_handle"
                className="w-full px-4 py-2.5 rounded-xl bg-white border border-zinc-300 text-sm text-zinc-950 placeholder:text-zinc-400 focus:outline-2 focus:outline-emerald-700"
              />
            </div>

            <Button type="submit" variant="primary" size="lg" className="w-full">
              {isLogin ? 'Continue with Meta' : 'Continue Free with Instagram'}
            </Button>

            <div className="flex items-center justify-center gap-1.5 text-[11px] text-zinc-500 pt-1">
              <ShieldCheck className="w-3.5 h-3.5 text-emerald-700" />
              Zero password storage &bull; Meta Official API
            </div>
          </form>
        )}
      </div>
    </div>
  )
}
