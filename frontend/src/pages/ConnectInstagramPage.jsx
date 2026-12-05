import { ArrowUpRight, Camera, ShieldCheck } from 'lucide-react'
import { BrandLogo } from '../components/ui/BrandLogo'

export function ConnectInstagramPage() {
  return (
    <main className="paper-grid flex min-h-screen flex-col bg-[#F7F4EE] px-4 py-8 text-zinc-900 sm:px-6 sm:py-12">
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
        <div className="w-full max-w-lg rounded-3xl border border-zinc-200/80 bg-[#FAF9F6] p-7 text-center shadow-[0_24px_70px_rgba(24,24,27,0.09)] sm:p-10">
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
          <a
            href="/api/instagram/connect"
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
