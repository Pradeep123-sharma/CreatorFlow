import { useState } from 'react'
import { ArrowRight, Eye, EyeOff, MessageCircle, ShieldCheck } from 'lucide-react'
import {
  getCsrfToken,
  getPostAuthDestination,
  navigateAfterAuthentication,
  registerAccount,
  resendVerificationEmail,
  signIn,
} from '../services/authService'

function AuthBackground() {
  return (
    <div aria-hidden="true" className="pointer-events-none fixed inset-0 z-0 overflow-hidden">
      <span className="clay-auth-orb absolute -top-6 left-1/4 h-28 w-28 rounded-full bg-[#D4FF3F]/90 opacity-80" />
      <span className="clay-auth-orb absolute bottom-10 -left-10 h-36 w-36 rounded-full bg-[#FF7D72]/90 opacity-85" />
      <span className="clay-auth-orb absolute right-8 top-1/3 h-24 w-24 rounded-full bg-[#EDD0FA]/95 opacity-80" />
    </div>
  )
}

function AuthHeader() {
  return (
    <header className="flex items-center justify-between">
      <a href="/" className="group inline-flex items-center gap-3 rounded-full pr-2">
        <span className="clay-pill flex h-10 w-10 items-center justify-center rounded-full bg-[#D4FF3F] text-base font-bold tracking-tight text-zinc-950 transition-transform duration-150 group-hover:scale-105">
          in
        </span>
        <span className="font-editorial text-2xl font-bold tracking-tight text-zinc-950">
          Influexa
        </span>
      </a>
      <a
        href="/"
        className="clay-pill inline-flex items-center rounded-full bg-white px-5 py-2.5 text-sm font-semibold text-zinc-950 transition hover:bg-[#E5FF8A] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-zinc-950"
      >
        Back to home
      </a>
    </header>
  )
}

export function AuthPage({ mode, redirectTo = '/dashboard' }) {
  const isRegister = mode === 'register'
  const requestedDashboardDestination = redirectTo === '/dashboard'
    || redirectTo.startsWith('/dashboard/')
    ? redirectTo
    : null
  const authRedirectQuery = requestedDashboardDestination
    ? `?redirectTo=${encodeURIComponent(requestedDashboardDestination)}`
    : ''
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [isPasswordVisible, setIsPasswordVisible] = useState(false)
  const [isConfirmPasswordVisible, setIsConfirmPasswordVisible] = useState(false)
  const [error, setError] = useState('')
  const [isSubmitting, setIsSubmitting] = useState(false)
  const [pendingVerificationEmail, setPendingVerificationEmail] = useState('')
  const [resendNotice, setResendNotice] = useState('')
  const [resendCooldown, setResendCooldown] = useState(0)
  const accountNotice = new URLSearchParams(window.location.search).get('notice') === 'password-changed'
    ? 'Your password was updated. Please log in again.'
    : ''

  const handleSubmit = async (event) => {
    event.preventDefault()
    setError('')
    if (isRegister && password !== confirmPassword) {
      setError('Passwords do not match.')
      return
    }
    if (isRegister && password.length < 8) {
      setError('Use at least 8 characters.')
      return
    }
    if (isRegister && new TextEncoder().encode(password).length > 72) {
      setError('Password must be 72 bytes or fewer.')
      return
    }
    setIsSubmitting(true)

    try {
      const csrf = await getCsrfToken()
      if (isRegister) {
        const result = await registerAccount(email.trim(), password, csrf)
        if (result?.verificationRequired !== false) {
          setPendingVerificationEmail(email.trim().toLowerCase())
          setIsSubmitting(false)
          return
        }
        await signIn(email.trim(), password, csrf)
        const accountDestination = redirectTo === '/admin'
          ? redirectTo
          : await getPostAuthDestination()
        const destination = accountDestination === '/dashboard'
          ? requestedDashboardDestination || accountDestination
          : accountDestination
        navigateAfterAuthentication(destination)
        return
      } else {
        await signIn(email.trim(), password, csrf)
        const accountDestination = redirectTo === '/admin'
          ? redirectTo
          : await getPostAuthDestination()
        const destination = accountDestination === '/dashboard'
          ? requestedDashboardDestination || accountDestination
          : accountDestination
        navigateAfterAuthentication(destination)
        return
      }
    } catch (submitError) {
      if (submitError.status === 403 && submitError.code === 'EMAIL_NOT_VERIFIED') {
        setPendingVerificationEmail(email.trim().toLowerCase())
        setError('')
      } else {
        setError(submitError.message)
      }
      setIsSubmitting(false)
    }
  }

  const handleResend = async () => {
    if (!pendingVerificationEmail || resendCooldown > 0) return
    setIsSubmitting(true)
    setResendNotice('')
    setError('')
    try {
      const csrf = await getCsrfToken()
      await resendVerificationEmail(pendingVerificationEmail, csrf)
      setResendNotice('If an unverified account exists for that email, a verification link has been sent.')
      setResendCooldown(60)
      const timer = window.setInterval(() => {
        setResendCooldown((current) => {
          if (current <= 1) {
            window.clearInterval(timer)
            return 0
          }
          return current - 1
        })
      }, 1000)
    } catch (resendError) {
      setError(resendError.message)
    } finally {
      setIsSubmitting(false)
    }
  }

  if (pendingVerificationEmail) {
    return (
      <main className="clay-auth relative isolate min-h-screen overflow-hidden px-4 py-6 text-zinc-900 sm:px-6 sm:py-8">
        <AuthBackground />
        <div className="relative z-10 mx-auto flex min-h-[calc(100vh-3rem)] w-full max-w-7xl flex-col">
          <AuthHeader />
          <div className="flex flex-1 items-center justify-center py-10">
            <section className="clay-auth-card w-full max-w-lg p-6 text-center sm:p-9">
              <span className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-emerald-100 text-emerald-800">
                <ShieldCheck className="h-5 w-5" />
              </span>
              <p className="mt-5 text-xs font-semibold uppercase tracking-[0.16em] text-emerald-800">Check your inbox</p>
              <h1 className="mt-2 font-editorial text-4xl text-zinc-950">Verify your email</h1>
              <p className="mt-3 text-sm leading-6 text-zinc-600">
                We sent a verification link to <strong>{pendingVerificationEmail}</strong>. Open the link to activate your account.
              </p>
              {(resendNotice || error) && (
                <p role={error ? 'alert' : 'status'} className={`mt-5 rounded-xl border px-4 py-3 text-sm ${error ? 'border-red-200 bg-red-50 text-red-800' : 'border-emerald-200 bg-emerald-50 text-emerald-900'}`}>
                  {error || resendNotice}
                </p>
              )}
              <button type="button" disabled={isSubmitting || resendCooldown > 0} onClick={handleResend} className="mt-6 w-full rounded-full bg-zinc-900 px-6 py-3.5 text-sm font-semibold text-[#F7F4EE] disabled:opacity-60">
                {resendCooldown > 0 ? `Resend available in ${resendCooldown}s` : 'Resend verification email'}
              </button>
              <a href={`/login${authRedirectQuery}`} className="mt-5 inline-block text-sm font-semibold text-emerald-800 underline-offset-4 hover:underline">Back to login</a>
            </section>
          </div>
          <footer className="flex items-center justify-center gap-2 pt-5 text-xs text-zinc-700">
            <ShieldCheck className="h-3.5 w-3.5" />
            Your Instagram password is never shared with Influexa.
          </footer>
        </div>
      </main>
    )
  }

  return (
    <main className="clay-auth relative isolate min-h-screen overflow-hidden px-4 py-6 text-zinc-900 sm:px-6 sm:py-8">
      <AuthBackground />
      <div className="relative z-10 mx-auto flex min-h-[calc(100vh-3rem)] w-full max-w-7xl flex-col">
        <AuthHeader />

        <div className="grid flex-1 items-center gap-10 py-8 lg:grid-cols-12 lg:gap-12">
          <section className="clay-auth-feature mx-auto max-w-lg space-y-6 text-center lg:col-span-6 lg:mx-0 lg:text-left">
            <p className="clay-pill inline-flex items-center gap-2.5 rounded-full bg-[#D4FF3F] px-4 py-2 text-xs font-semibold text-zinc-950">
              <ShieldCheck className="h-4 w-4" />
              Built on Meta’s official Instagram API
            </p>
            <h1 className="font-editorial text-4xl font-normal leading-[1.05] tracking-tight text-zinc-950 sm:text-5xl lg:text-6xl">
              {isRegister ? (
                <>
                  A calmer way to
                  <br />
                  <span className="italic text-emerald-700">grow your DMs.</span>
                </>
              ) : (
                <>
                  Welcome back
                  <br />
                  <span className="italic text-emerald-700">to your studio.</span>
                </>
              )}
            </h1>
            <p className="mx-auto max-w-lg text-base leading-7 text-zinc-700 sm:text-lg lg:mx-0">
              Sign in to your Influexa workspace, then securely connect your
              Instagram Creator or Business account.
            </p>
            <div className="clay-card mx-auto inline-flex max-w-md items-center gap-4 rounded-2xl bg-[#EDD0FA]/90 p-3.5 text-left lg:mx-0">
              <div className="clay-card-sm relative flex h-16 w-20 shrink-0 items-center justify-center overflow-hidden rounded-xl bg-white">
                <span className="absolute bottom-1 left-2 h-9 w-12 rotate-[-8deg] rounded-lg bg-[#CB83E8] shadow-[inset_3px_3px_7px_rgba(255,255,255,0.65),inset_-3px_-4px_8px_rgba(15,15,18,0.14)]" />
                <span className="absolute right-2 top-1 flex h-9 w-12 rotate-[7deg] items-center justify-center rounded-lg border border-black/5 bg-[#D4FF3F] shadow-[0_4px_8px_rgba(15,15,18,0.18),inset_3px_3px_7px_rgba(255,255,255,0.65)]">
                  <MessageCircle className="h-5 w-5 text-zinc-950" />
                </span>
              </div>
              <div className="pr-2">
                <p className="font-mono text-[11px] font-bold uppercase tracking-wider text-zinc-950">
                  Instant DM Engine
                </p>
                <p className="mt-0.5 text-sm leading-5 text-zinc-700">
                  Your keyword triggers &amp; creator playbooks are ready.
                </p>
              </div>
            </div>
          </section>

          <section className="clay-auth-card mx-auto w-full max-w-[480px] p-6 sm:p-8 lg:col-span-6 lg:p-10">
            <div className="mb-7">
              <p className="font-mono text-xs font-bold uppercase tracking-[0.16em] text-zinc-700">
                {isRegister ? 'Get started' : 'Your workspace'}
              </p>
              <h2 className="mt-2 font-editorial text-3xl text-zinc-950">
                {isRegister ? 'Create your account' : 'Log in'}
              </h2>
              <p className="mt-2 text-sm text-zinc-600">
                {isRegister
                  ? 'Start with your email and a password.'
                  : 'Pick up right where you left off.'}
              </p>
            </div>

            <form onSubmit={handleSubmit} className="space-y-5">
              <div>
                <label
                  htmlFor="auth-email"
                  className="mb-2 block text-sm font-semibold text-zinc-800"
                >
                  Email
                </label>
                <input
                  id="auth-email"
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

              <div>
                <label
                  htmlFor="auth-password"
                  className="mb-2 block text-sm font-semibold text-zinc-800"
                >
                  Password
                </label>
                <div className="relative">
                  <input
                    id="auth-password"
                    type={isPasswordVisible ? 'text' : 'password'}
                    name="password"
                    autoComplete={isRegister ? 'new-password' : 'current-password'}
                    minLength={isRegister ? 8 : undefined}
                    maxLength={72}
                    required
                    value={password}
                    onChange={(event) => setPassword(event.target.value)}
                    placeholder={isRegister ? 'At least 8 characters' : 'Your password'}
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
                {isRegister && (
                  <p className="mt-2 text-xs text-zinc-500">
                    Use at least 8 characters.
                  </p>
                )}
              </div>

              {!isRegister && (
                <div className="-mt-2 text-right">
                  <a
                    href="/forgot-password"
                    className="text-sm font-semibold text-emerald-800 underline-offset-4 hover:underline"
                  >
                    Forgot password?
                  </a>
                </div>
              )}

              {isRegister && (
                <div>
                  <label
                    htmlFor="auth-confirm-password"
                    className="mb-2 block text-sm font-semibold text-zinc-800"
                  >
                    Confirm password
                  </label>
                  <div className="relative">
                    <input
                      id="auth-confirm-password"
                      type={isConfirmPasswordVisible ? 'text' : 'password'}
                      name="confirmPassword"
                      autoComplete="new-password"
                      maxLength={72}
                      required
                      value={confirmPassword}
                      onChange={(event) => setConfirmPassword(event.target.value)}
                      placeholder="Re-enter your password"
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
              )}

              {accountNotice && (
                <p role="status" className="rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-900">
                  {accountNotice}
                </p>
              )}
              {error && (
                <p
                  role="alert"
                  className="rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800"
                >
                  {error}
                </p>
              )}

              <button
                type="submit"
                disabled={isSubmitting}
                className="flex w-full items-center justify-center gap-2 rounded-full border border-zinc-900 bg-zinc-900 px-6 py-3.5 text-sm font-semibold text-[#F7F4EE] shadow-sm transition hover:bg-zinc-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-700 disabled:cursor-wait disabled:opacity-60"
              >
                {isSubmitting
                  ? 'Please wait…'
                  : isRegister
                    ? 'Create account'
                    : 'Log in'}
                {!isSubmitting && <ArrowRight className="h-4 w-4" />}
              </button>
            </form>

            <p className="mt-6 text-center text-sm text-zinc-600">
              {isRegister ? 'Already have an account?' : 'New to Influexa?'}{' '}
              <a
                href={`${isRegister ? '/login' : '/register'}${authRedirectQuery}`}
                className="font-semibold text-emerald-800 underline-offset-4 hover:underline"
              >
                {isRegister ? 'Log in' : 'Create an account'}
              </a>
            </p>
          </section>
        </div>

        <footer className="flex items-center justify-center gap-2 pt-5 text-xs text-zinc-700">
          <ShieldCheck className="h-3.5 w-3.5 text-emerald-700" />
          Your Instagram password is never shared with Influexa.
        </footer>
      </div>
    </main>
  )
}
