import { useState } from 'react'
import { ArrowRight, Eye, EyeOff, ShieldCheck } from 'lucide-react'
import { BrandLogo } from '../components/ui/BrandLogo'
import {
  getCsrfToken,
  registerAccount,
  signIn,
} from '../services/authService'
import { fetchInstagramStatus } from '../services/instagramService'

export function AuthPage({ mode }) {
  const isRegister = mode === 'register'
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [isPasswordVisible, setIsPasswordVisible] = useState(false)
  const [isConfirmPasswordVisible, setIsConfirmPasswordVisible] = useState(false)
  const [error, setError] = useState('')
  const [isSubmitting, setIsSubmitting] = useState(false)

  const handleSubmit = async (event) => {
    event.preventDefault()
    setError('')
    if (isRegister && password !== confirmPassword) {
      setError('Passwords do not match.')
      return
    }
    setIsSubmitting(true)

    try {
      const csrf = await getCsrfToken()
      if (isRegister) {
        await registerAccount(email.trim(), password, csrf)
      }
      await signIn(email.trim(), password, csrf)
      const instagramStatus = await fetchInstagramStatus()
      window.location.assign(
        instagramStatus.connected ? '/dashboard' : '/connect-instagram',
      )
    } catch (submitError) {
      setError(submitError.message)
      setIsSubmitting(false)
    }
  }

  return (
    <main className="paper-grid min-h-screen bg-[#F7F4EE] px-4 py-8 text-zinc-900 sm:px-6 sm:py-12">
      <div className="mx-auto flex min-h-[calc(100vh-4rem)] w-full max-w-6xl flex-col">
        <header className="flex items-center justify-between">
          <BrandLogo />
          <a
            href="/"
            className="text-sm font-medium text-zinc-600 transition-colors hover:text-zinc-950"
          >
            Back to home
          </a>
        </header>

        <div className="grid flex-1 items-center gap-12 py-12 lg:grid-cols-2 lg:gap-20">
          <section className="mx-auto max-w-lg text-center lg:mx-0 lg:text-left">
            <p className="mb-5 inline-flex items-center gap-2 rounded-full border border-emerald-800/15 bg-white/70 px-3.5 py-2 text-xs font-semibold text-emerald-800">
              <ShieldCheck className="h-4 w-4" />
              Built on Meta’s official Instagram API
            </p>
            <h1 className="font-editorial text-5xl font-normal leading-[1.05] tracking-tight text-zinc-950 sm:text-6xl">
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
            <p className="mx-auto mt-5 max-w-md text-sm leading-7 text-zinc-600 sm:text-base lg:mx-0">
              Sign in to your Influexa workspace, then securely connect your
              Instagram Creator or Business account.
            </p>
          </section>

          <section className="mx-auto w-full max-w-md rounded-3xl border border-zinc-200/80 bg-[#FAF9F6] p-6 shadow-[0_24px_70px_rgba(24,24,27,0.09)] sm:p-9">
            <div className="mb-7">
              <p className="text-xs font-semibold uppercase tracking-[0.16em] text-emerald-800">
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
                href={isRegister ? '/login' : '/register'}
                className="font-semibold text-emerald-800 underline-offset-4 hover:underline"
              >
                {isRegister ? 'Log in' : 'Create an account'}
              </a>
            </p>
          </section>
        </div>

        <footer className="flex items-center justify-center gap-2 text-xs text-zinc-500">
          <ShieldCheck className="h-3.5 w-3.5 text-emerald-700" />
          Your Instagram password is never shared with Influexa.
        </footer>
      </div>
    </main>
  )
}
