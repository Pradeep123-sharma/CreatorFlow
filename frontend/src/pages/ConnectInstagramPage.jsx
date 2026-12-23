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
            href="/"
            className="clay-pill rounded-full bg-white px-5 py-2.5 text-sm font-semibold text-zinc-950 transition hover:bg-[#E5FF8A]"
          >
            Back to home
          </a>
        </header>

        <section className="flex flex-1 items-center justify-center py-10 sm:py-12">
          <div className="clay-auth-card w-full max-w-lg p-7 text-center sm:p-10">
            <div className="clay-card mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-[#D4FF3F] text-zinc-950">
              <Camera className="h-7 w-7" />
            </div>
            <p className="mt-6 font-mono text-xs font-bold uppercase tracking-[0.16em] text-zinc-700">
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
              className="clay-pill mt-8 inline-flex w-full items-center justify-center gap-2 rounded-full bg-[#D4FF3F] px-6 py-3.5 text-sm font-semibold text-zinc-950 transition hover:bg-[#E5FF8A] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-zinc-950"
            >
              Continue with Instagram
              <ArrowUpRight className="h-4 w-4" />
            </a>
            <p className="mt-5 inline-flex items-center justify-center gap-2 text-xs text-zinc-700">
              <ShieldCheck className="h-3.5 w-3.5 text-emerald-700" />
              Secure authorization by Meta OAuth
            </p>
          </div>
        </section>
      </div>
    </main>
  )
}
