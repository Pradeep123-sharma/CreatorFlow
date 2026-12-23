import { useEffect, useState } from 'react'
import {
  ArrowLeft,
  ArrowRight,
  Eye,
  EyeOff,
  KeyRound,
  Mail,
  ShieldCheck,
} from 'lucide-react'
import { BrandLogo } from '../components/ui/BrandLogo'
import {
  forgotPassword,
  getCsrfToken,
  resetPassword,
  verifyEmailToken,
} from '../services/authService'
import { confirmEmailChange } from '../services/accountSettingsService'

function PasswordRecoveryLayout({
  icon: Icon,
  eyebrow,
  title,
  description,
  children,
}) {
  return (
    <main className="clay-auth relative isolate flex min-h-screen flex-col overflow-hidden px-4 py-6 text-zinc-900 sm:px-6 sm:py-8">
      <div aria-hidden="true" className="pointer-events-none fixed inset-0 z-0 overflow-hidden">
        <span className="clay-auth-orb absolute -top-6 left-1/4 h-28 w-28 rounded-full bg-[#D4FF3F]/90 opacity-80" />
        <span className="clay-auth-orb absolute bottom-10 -left-10 h-36 w-36 rounded-full bg-[#FF7D72]/90 opacity-85" />
        <span className="clay-auth-orb absolute right-8 top-1/3 h-24 w-24 rounded-full bg-[#EDD0FA]/95 opacity-80" />
      </div>
      <div className="relative z-10 mx-auto flex min-h-[calc(100vh-3rem)] w-full max-w-7xl flex-col">
        <header className="flex items-center justify-between">
          <BrandLogo />
          <a
            href="/login"
            className="clay-pill inline-flex items-center gap-2 rounded-full bg-white px-5 py-2.5 text-sm font-semibold text-zinc-950 transition hover:bg-[#E5FF8A]"
          >
            <ArrowLeft className="h-4 w-4" />
            Back to log in
          </a>
        </header>

        <section className="flex flex-1 items-center justify-center py-10 sm:py-12">
          <div className="clay-auth-card w-full max-w-md p-6 sm:p-9">
            <div className="mb-7">
              <span className="clay-card mb-5 flex h-12 w-12 items-center justify-center rounded-2xl bg-[#D4FF3F] text-zinc-950">
                <Icon className="h-5 w-5" aria-hidden="true" />
              </span>
              <p className="font-mono text-xs font-bold uppercase tracking-[0.16em] text-zinc-700">
                {eyebrow}
              </p>
              <h1 className="mt-2 font-editorial text-3xl text-zinc-950 sm:text-4xl">
                {title}
              </h1>
              <p className="mt-3 text-sm leading-6 text-zinc-600">
                {description}
              </p>
            </div>

            {children}
          </div>
        </section>

        <footer className="flex items-center justify-center gap-2 pt-5 text-xs text-zinc-700">
          <ShieldCheck className="h-3.5 w-3.5 text-emerald-700" />
          Your account security matters to us.
        </footer>
      </div>
    </main>
  )
}

export function ForgotPasswordPage() {
  const [email, setEmail] = useState('')
  const [notice, setNotice] = useState('')
  const [error, setError] = useState('')
  const [isSubmitting, setIsSubmitting] = useState(false)

  const handleSubmit = async (event) => {
    event.preventDefault()
    setNotice('')
    setError('')
    setIsSubmitting(true)
    try {
      const csrf = await getCsrfToken()
      await forgotPassword(email, csrf)
      setNotice('If an account exists for that email, a password reset link has been sent.')
    } catch (submitError) {
      setError(submitError.message)
    } finally {
      setIsSubmitting(false)
    }
  }

  return (
    <PasswordRecoveryLayout
      icon={Mail}
      eyebrow="Account recovery"
      title="Forgot your password?"
      description="Enter the email address you used to create your account and we’ll help you get back in."
    >
      <form onSubmit={handleSubmit} className="space-y-5">
        <div>
          <label
            htmlFor="recovery-email"
            className="mb-2 block text-sm font-semibold text-zinc-800"
          >
            Email
          </label>
          <input
            id="recovery-email"
            type="email"
            name="email"
            autoComplete="email"
            required
            value={email}
            onChange={(event) => setEmail(event.target.value)}
            placeholder="you@example.com"
            className="w-full rounded-xl border border-zinc-300 bg-white px-4 py-3 text-sm text-zinc-950 outline-none transition focus:border-emerald-700 focus:ring-2 focus:ring-emerald-700/15"
          />
        </div>

        {(notice || error) && (
          <p
            role={error ? 'alert' : 'status'}
            className={`rounded-xl border px-4 py-3 text-sm leading-5 ${
              error
                ? 'border-red-200 bg-red-50 text-red-800'
                : 'border-emerald-200 bg-emerald-50 text-emerald-900'
            }`}
          >
            {error || notice}
          </p>
        )}

        <button
          type="submit"
          disabled={isSubmitting}
          className="flex w-full items-center justify-center gap-2 rounded-full border border-zinc-900 bg-zinc-900 px-6 py-3.5 text-sm font-semibold text-[#F7F4EE] shadow-sm transition hover:bg-zinc-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-700"
        >
          {isSubmitting ? 'Sending…' : 'Send reset link'}
          <ArrowRight className="h-4 w-4" />
        </button>
      </form>

      <p className="mt-6 text-center text-sm text-zinc-600">
        Remember your password?{' '}
        <a
          href="/login"
          className="font-semibold text-emerald-800 underline-offset-4 hover:underline"
        >
          Log in
        </a>
      </p>
    </PasswordRecoveryLayout>
  )
}

export function VerifyEmailPage() {
  const [status, setStatus] = useState('loading')
  const [message, setMessage] = useState('Verifying your email…')

  useEffect(() => {
    let cancelled = false
    async function verify() {
      const query = new URLSearchParams(window.location.search)
      const token = query.get('token')
      const isEmailChange = query.get('mode') === 'email-change'
      if (!token) {
        setStatus('invalid')
        setMessage('This verification link is missing its token.')
        return
      }
      try {
        const result = isEmailChange
          ? await confirmEmailChange(token)
          : await verifyEmailToken(token, await getCsrfToken())
        if (!cancelled) {
          setStatus('verified')
          setMessage(result.message || (isEmailChange
            ? 'Your email address has been updated. Please log in with your new email.'
            : 'Email verified successfully. You can now log in.'))
        }
      } catch (verifyError) {
        if (cancelled) return
        setStatus('invalid')
        setMessage(verifyError.message || 'This verification link is invalid or has expired.')
      }
    }
    verify()
    return () => { cancelled = true }
  }, [])

  return (
    <PasswordRecoveryLayout
      icon={ShieldCheck}
      eyebrow={new URLSearchParams(window.location.search).get('mode') === 'email-change' ? 'Email change verification' : 'Email verification'}
      title={new URLSearchParams(window.location.search).get('mode') === 'email-change'
        ? status === 'verified' ? 'Email updated' : status === 'loading' ? 'Verifying email' : 'Link unavailable'
        : status === 'verified' ? 'Email verified' : status === 'loading' ? 'Verifying email' : 'Link unavailable'}
      description={message}
    >
      {status === 'verified' ? (
        <a href="/login" className="flex w-full items-center justify-center gap-2 rounded-full bg-zinc-900 px-6 py-3.5 text-sm font-semibold text-[#F7F4EE]">
          Continue to login
          <ArrowRight className="h-4 w-4" />
        </a>
      ) : status === 'invalid' ? (
        <div className="space-y-3">
          <a href="/login" className="flex w-full items-center justify-center gap-2 rounded-full bg-zinc-900 px-6 py-3.5 text-sm font-semibold text-[#F7F4EE]">
            Go to login
          </a>
          <a href="/register" className="block text-center text-sm font-semibold text-emerald-800 underline-offset-4 hover:underline">
            Create another account
          </a>
        </div>
      ) : (
        <div className="h-2 overflow-hidden rounded-full bg-zinc-200">
          <div className="h-full w-1/2 animate-pulse rounded-full bg-emerald-700" />
        </div>
      )}
    </PasswordRecoveryLayout>
  )
}

export function ResetPasswordPage() {
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [isPasswordVisible, setIsPasswordVisible] = useState(false)
  const [isConfirmPasswordVisible, setIsConfirmPasswordVisible] =
    useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [isSubmitting, setIsSubmitting] = useState(false)
  const hasResetToken = Boolean(
    new URLSearchParams(window.location.search).get('token'),
  )

  const handleSubmit = async (event) => {
    event.preventDefault()
    setError('')
    setNotice('')

    if (!hasResetToken) {
      setError('This reset link is missing its token. Request a new reset link.')
      return
    }

    if (password !== confirmPassword) {
      setError('Passwords do not match.')
      return
    }
    if (password.length < 8) {
      setError('Use at least 8 characters.')
      return
    }
    if (new TextEncoder().encode(password).length > 72) {
      setError('Password must be 72 bytes or fewer.')
      return
    }
    setIsSubmitting(true)
    try {
      const csrf = await getCsrfToken()
      const token = new URLSearchParams(window.location.search).get('token')
      const result = await resetPassword(token, password, csrf)
      setNotice(result.message || 'Password reset successfully. You can now log in.')
    } catch (submitError) {
      setError(submitError.message)
    } finally {
      setIsSubmitting(false)
    }
  }

  return (
    <PasswordRecoveryLayout
      icon={KeyRound}
      eyebrow="Choose a new password"
      title="Reset your password"
      description="Create a new password for your Influexa account. Choose at least 8 characters."
    >
      <form onSubmit={handleSubmit} className="space-y-5">
        <div>
          <label
            htmlFor="reset-password"
            className="mb-2 block text-sm font-semibold text-zinc-800"
          >
            New password
          </label>
          <div className="relative">
            <input
              id="reset-password"
              type={isPasswordVisible ? 'text' : 'password'}
              name="password"
              autoComplete="new-password"
              minLength={8}
              maxLength={72}
              required
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              placeholder="At least 8 characters"
              className="w-full rounded-xl border border-zinc-300 bg-white px-4 py-3 pr-12 text-sm text-zinc-950 outline-none transition focus:border-emerald-700 focus:ring-2 focus:ring-emerald-700/15"
            />
            <button
              type="button"
              aria-label={isPasswordVisible ? 'Hide password' : 'Show password'}
              aria-pressed={isPasswordVisible}
              onClick={() => setIsPasswordVisible((visible) => !visible)}
              className="absolute inset-y-0 right-0 flex items-center px-4 text-zinc-500 transition hover:text-zinc-900 focus-visible:outline-2 focus-visible:outline-offset-[-4px] focus-visible:outline-emerald-700"
            >
              {isPasswordVisible ? (
                <EyeOff className="h-4 w-4" aria-hidden="true" />
              ) : (
                <Eye className="h-4 w-4" aria-hidden="true" />
              )}
            </button>
          </div>
        </div>

        <div>
          <label
            htmlFor="reset-confirm-password"
            className="mb-2 block text-sm font-semibold text-zinc-800"
          >
            Confirm new password
          </label>
          <div className="relative">
            <input
              id="reset-confirm-password"
              type={isConfirmPasswordVisible ? 'text' : 'password'}
              name="confirmPassword"
              autoComplete="new-password"
              maxLength={72}
              required
              value={confirmPassword}
              onChange={(event) => setConfirmPassword(event.target.value)}
              placeholder="Re-enter your new password"
              className="w-full rounded-xl border border-zinc-300 bg-white px-4 py-3 pr-12 text-sm text-zinc-950 outline-none transition focus:border-emerald-700 focus:ring-2 focus:ring-emerald-700/15"
            />
            <button
              type="button"
              aria-label={
                isConfirmPasswordVisible
                  ? 'Hide confirm password'
                  : 'Show confirm password'
              }
              aria-pressed={isConfirmPasswordVisible}
              onClick={() =>
                setIsConfirmPasswordVisible((visible) => !visible)
              }
              className="absolute inset-y-0 right-0 flex items-center px-4 text-zinc-500 transition hover:text-zinc-900 focus-visible:outline-2 focus-visible:outline-offset-[-4px] focus-visible:outline-emerald-700"
            >
              {isConfirmPasswordVisible ? (
                <EyeOff className="h-4 w-4" aria-hidden="true" />
              ) : (
                <Eye className="h-4 w-4" aria-hidden="true" />
              )}
            </button>
          </div>
        </div>

        {(error || notice) && (
          <p
            role={error ? 'alert' : 'status'}
            className={`rounded-xl border px-4 py-3 text-sm leading-5 ${
              error
                ? 'border-red-200 bg-red-50 text-red-800'
                : 'border-amber-200 bg-amber-50 text-amber-900'
            }`}
          >
            {error || notice}
          </p>
        )}

        <button
          type="submit"
          disabled={isSubmitting || Boolean(notice)}
          className="flex w-full items-center justify-center gap-2 rounded-full border border-zinc-900 bg-zinc-900 px-6 py-3.5 text-sm font-semibold text-[#F7F4EE] shadow-sm transition hover:bg-zinc-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-700"
        >
          {isSubmitting ? 'Resetting…' : notice ? 'Password reset' : 'Reset password'}
          <ArrowRight className="h-4 w-4" />
        </button>
      </form>

      <p className="mt-6 text-center text-sm text-zinc-600">
        Need a new reset link?{' '}
        <a
          href="/forgot-password"
          className="font-semibold text-emerald-800 underline-offset-4 hover:underline"
        >
          Start again
        </a>
      </p>
    </PasswordRecoveryLayout>
  )
}
