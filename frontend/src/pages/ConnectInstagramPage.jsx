import { ArrowUpRight, Camera, ShieldCheck } from 'lucide-react'
import { BrandLogo } from '../components/ui/BrandLogo'
import { beginInstagramOAuth } from '../services/instagramService'
import { getPendingPlaybookId } from '../data/playbookTemplateStorage'

const oauthErrors = {
  account_conflict: 'This Instagram account is already connected to another CreatorFlow user.',
  authorization_failed: 'Instagram authorization could not be completed. Please try again.',
  cancelled: 'Instagram authorization was cancelled. You can try again when ready.',
  connection_failed: 'The connection could not be confirmed. Please try again.',
  invalid_state: 'Your connection attempt expired. Please start again.',
  meta_api_error: 'Meta could not complete the authorization. Please try again.',
  no_accounts_found: 'No eligible Instagram Creator or Business account was found.',
}

export function ConnectInstagramPage() {
  const params = new URLSearchParams(window.location.search)
  const oauthError = params.get('oauth') === 'error'
    ? oauthErrors[params.get('reason')] || 'Instagram connection failed. Please try again.'
    : ''

  return (
    <main className="clay-auth flex min-h-screen flex-col px-4 py-8 text-zinc-900 sm:px-6 sm:py-12">
      <header className="mx-auto flex w-full max-w-6xl items-center justify-between">
        <BrandLogo />
        <a
          href="/"
          className="text-sm font-medium text-zinc-600 transition-colors hover:text-zinc-950"
        >
          Back to home
        </a>
      </header>

      <section className="flex flex-1 items-center justify-center py-12">
        <div className="clay-auth-card w-full max-w-lg p-7 text-center sm:p-10">
          <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-emerald-100 text-emerald-800">
            <Camera className="h-7 w-7" />
          </div>
          <p className="mt-6 text-xs font-semibold uppercase tracking-[0.16em] text-emerald-800">
            One last step
          </p>
          <h1 className="mt-2 font-editorial text-4xl text-zinc-950 sm:text-5xl">
            Connect Instagram
          </h1>
          <p className="mx-auto mt-4 max-w-sm text-sm leading-7 text-zinc-600">
            Authorize your Instagram Creator or Business account through
            Instagram’s official sign-in. Influexa never asks for your
            Instagram password.
          </p>
          {oauthError && (
            <p role="alert" className="mt-5 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-left text-sm text-red-800">
              {oauthError}
            </p>
          )}
          <a
            href="/api/instagram/connect"
            onClick={(event) => {
              if (event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return
              event.preventDefault()
              const destination = getPendingPlaybookId()
                ? '/dashboard/automation-builder'
                : '/dashboard'
              beginInstagramOAuth(destination)
            }}
            className="mt-8 inline-flex w-full items-center justify-center gap-2 rounded-full border border-zinc-900 bg-zinc-900 px-6 py-3.5 text-sm font-semibold text-[#F7F4EE] shadow-sm transition hover:bg-zinc-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-700"
          >
            Continue with Instagram
            <ArrowUpRight className="h-4 w-4" />
          </a>
          <p className="mt-5 inline-flex items-center justify-center gap-2 text-xs text-zinc-500">
            <ShieldCheck className="h-3.5 w-3.5 text-emerald-700" />
            Secure authorization by Meta OAuth
          </p>
        </div>
      </section>
    </main>
  )
}
