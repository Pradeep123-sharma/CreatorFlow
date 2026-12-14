import { useState } from 'react'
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

function PasswordRecoveryLayout({
  icon: Icon,
  eyebrow,
  title,
  description,
  children,
}) {
  return (
    <main className="paper-grid flex min-h-screen flex-col bg-[#F7F4EE] px-4 py-8 text-zinc-900 sm:px-6 sm:py-12">
      <header className="mx-auto flex w-full max-w-6xl items-center justify-between">
        <BrandLogo />
        <a
          href="/login"
          className="inline-flex items-center gap-2 text-sm font-medium text-zinc-600 transition-colors hover:text-zinc-950"
        >
          <ArrowLeft className="h-4 w-4" />
          Back to log in
        </a>
      </header>

      <section className="flex flex-1 items-center justify-center py-12">
        <div className="w-full max-w-md rounded-3xl border border-zinc-200/80 bg-[#FAF9F6] p-6 shadow-[0_24px_70px_rgba(24,24,27,0.09)] sm:p-9">
          <div className="mb-7">
            <span className="mb-5 flex h-12 w-12 items-center justify-center rounded-2xl border border-emerald-800/10 bg-emerald-50 text-emerald-800">
              <Icon className="h-5 w-5" aria-hidden="true" />
            </span>
            <p className="text-xs font-semibold uppercase tracking-[0.16em] text-emerald-800">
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

      <footer className="flex items-center justify-center gap-2 text-xs text-zinc-500">
        <ShieldCheck className="h-3.5 w-3.5 text-emerald-700" />
        Your account security matters to us.
      </footer>
    </main>
  )
}

export function ForgotPasswordPage() {
  const [email, setEmail] = useState('')
  const [notice, setNotice] = useState('')

  const handleSubmit = (event) => {
    event.preventDefault()
    setNotice(
      'Password recovery is not connected yet. No reset email has been sent.',
    )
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

        {notice && (
          <p
            role="status"
            className="rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm leading-5 text-amber-900"
          >
            {notice}
          </p>
        )}

        <button
          type="submit"
          className="flex w-full items-center justify-center gap-2 rounded-full border border-zinc-900 bg-zinc-900 px-6 py-3.5 text-sm font-semibold text-[#F7F4EE] shadow-sm transition hover:bg-zinc-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-700"
        >
          Send reset link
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

export function ResetPasswordPage() {
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [isPasswordVisible, setIsPasswordVisible] = useState(false)
  const [isConfirmPasswordVisible, setIsConfirmPasswordVisible] =
    useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const hasResetToken = Boolean(
    new URLSearchParams(window.location.search).get('token'),
  )

  const handleSubmit = (event) => {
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

    setNotice(
      'Password reset is not connected yet. Your password has not been changed.',
    )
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
          className="flex w-full items-center justify-center gap-2 rounded-full border border-zinc-900 bg-zinc-900 px-6 py-3.5 text-sm font-semibold text-[#F7F4EE] shadow-sm transition hover:bg-zinc-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-700"
        >
          Reset password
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
