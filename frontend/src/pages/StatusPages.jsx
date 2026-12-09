import {
  ArrowLeft,
  ArrowRight,
  Compass,
  Home,
  LockKeyhole,
  ShieldAlert,
  Sparkles,
} from 'lucide-react'
import { BrandLogo } from '../components/ui/BrandLogo'

function StatusPage({ icon: Icon, marker, eyebrow, title, description, children }) {
  return (
    <main className="paper-grid flex min-h-screen flex-col bg-[#F7F4EE] px-4 py-8 text-zinc-900 sm:px-6 sm:py-12">
      <header className="mx-auto flex w-full max-w-6xl items-center justify-between">
        <BrandLogo />
        <a
          href="/"
          className="inline-flex items-center gap-2 text-sm font-medium text-zinc-600 transition-colors hover:text-zinc-950"
        >
          <Home className="h-4 w-4" />
          Home
        </a>
      </header>

      <section className="flex flex-1 items-center justify-center py-12">
        <div className="grid w-full max-w-5xl items-center gap-10 rounded-[2rem] border border-zinc-200/80 bg-[#FAF9F6]/95 p-6 shadow-[0_24px_70px_rgba(24,24,27,0.09)] sm:p-10 md:grid-cols-[1fr_0.9fr] md:gap-12 md:p-12">
          <div>
            <p className="inline-flex items-center gap-2 rounded-full border border-emerald-800/15 bg-white/70 px-3.5 py-2 text-xs font-semibold text-emerald-800">
              <Sparkles className="h-3.5 w-3.5" />
              {eyebrow}
            </p>
            <h1 className="mt-5 font-editorial text-4xl leading-tight text-zinc-950 sm:text-5xl">
              {title}
            </h1>
            <p className="mt-4 max-w-md text-sm leading-7 text-zinc-600 sm:text-base">
              {description}
            </p>
            {children}
          </div>

          <div
            aria-hidden="true"
            className="relative mx-auto flex aspect-square w-full max-w-xs items-center justify-center"
          >
            <div className="absolute inset-5 rounded-[2.5rem] border border-emerald-900/10 bg-emerald-50/70 rotate-6" />
            <div className="absolute inset-9 rounded-[2rem] border border-zinc-200 bg-white/80 -rotate-6" />
            <div className="relative flex h-40 w-40 flex-col items-center justify-center rounded-[2rem] border border-zinc-200 bg-[#FAF9F6] shadow-[0_18px_45px_rgba(24,24,27,0.12)]">
              <span className="font-editorial text-5xl leading-none text-emerald-800">
                {marker}
              </span>
              <Icon className="mt-3 h-7 w-7 text-zinc-500" strokeWidth={1.6} />
            </div>
            <div className="absolute right-4 top-8 flex h-12 w-12 items-center justify-center rounded-2xl border border-emerald-100 bg-white text-emerald-700 shadow-sm">
              <Compass className="h-5 w-5" />
            </div>
            <div className="absolute bottom-8 left-2 flex h-12 w-12 items-center justify-center rounded-2xl border border-zinc-200 bg-white text-zinc-700 shadow-sm">
              <LockKeyhole className="h-5 w-5" />
            </div>
            <span className="absolute bottom-5 right-5 h-3 w-3 rounded-full bg-emerald-500 ring-4 ring-emerald-100" />
          </div>
        </div>
      </section>

      <footer className="flex items-center justify-center gap-2 text-xs text-zinc-500">
        <ShieldAlert className="h-3.5 w-3.5 text-emerald-700" />
        Your workspace is protected by secure sign-in.
      </footer>
    </main>
  )
}

export function NotFoundPage() {
  return (
    <StatusPage
      icon={Compass}
      marker="404"
      eyebrow="Off the map"
      title="This page wandered off."
      description="We couldn’t find the page you were looking for. It may have moved, or the link might be out of date."
    >
      <a
        href="/"
        className="mt-7 inline-flex items-center gap-2 rounded-full bg-zinc-900 px-6 py-3 text-sm font-semibold text-[#F7F4EE] transition hover:bg-zinc-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-700"
      >
        <ArrowLeft className="h-4 w-4" />
        Back to home
      </a>
    </StatusPage>
  )
}

export function UnauthorizedPage() {
  return (
    <StatusPage
      icon={LockKeyhole}
      marker="401"
      eyebrow="Members only"
      title="Your studio is waiting."
      description="You need to be signed in to view this page. Log in to continue to your Influexa workspace."
    >
      <div className="mt-7 flex flex-wrap gap-3">
        <a
          href="/login"
          className="inline-flex items-center gap-2 rounded-full bg-zinc-900 px-6 py-3 text-sm font-semibold text-[#F7F4EE] transition hover:bg-zinc-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-700"
        >
          Log in
          <ArrowRight className="h-4 w-4" />
        </a>
        <a
          href="/register"
          className="inline-flex items-center gap-2 rounded-full border border-zinc-300 bg-white px-6 py-3 text-sm font-semibold text-zinc-800 transition hover:bg-zinc-50 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-700"
        >
          Create account
        </a>
      </div>
    </StatusPage>
  )
}
