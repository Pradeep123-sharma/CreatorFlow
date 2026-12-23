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
            className="clay-pill inline-flex items-center gap-2 rounded-full bg-white px-5 py-2.5 text-sm font-semibold text-zinc-950 transition hover:bg-[#E5FF8A]"
          >
            <Home className="h-4 w-4" />
            Home
          </a>
        </header>

        <section className="flex flex-1 items-center justify-center py-10 sm:py-12">
          <div className="clay-auth-card grid w-full max-w-5xl items-center gap-10 p-6 sm:p-10 md:grid-cols-[1fr_0.9fr] md:gap-12 md:p-12">
            <div>
              <p className="clay-pill inline-flex items-center gap-2 rounded-full bg-[#D4FF3F] px-3.5 py-2 text-xs font-semibold text-zinc-950">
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
              <div className="clay-card absolute inset-5 rotate-6 rounded-[2.5rem] bg-[#EDD0FA]" />
              <div className="clay-card absolute inset-9 -rotate-6 rounded-[2rem] bg-[#FFB4AD]" />
              <div className="clay-card relative flex h-40 w-40 flex-col items-center justify-center rounded-[2rem] bg-[#D4FF3F]">
                <span className="font-editorial text-5xl leading-none text-zinc-950">
                  {marker}
                </span>
                <Icon className="mt-3 h-7 w-7 text-zinc-700" strokeWidth={1.6} />
              </div>
              <div className="clay-card absolute right-4 top-8 flex h-12 w-12 items-center justify-center rounded-2xl bg-white text-zinc-900">
                <Compass className="h-5 w-5" />
              </div>
              <div className="clay-card absolute bottom-8 left-2 flex h-12 w-12 items-center justify-center rounded-2xl bg-white text-zinc-900">
                <LockKeyhole className="h-5 w-5" />
              </div>
              <span className="absolute bottom-5 right-5 h-3 w-3 rounded-full bg-[#D4FF3F] ring-4 ring-white" />
            </div>
          </div>
        </section>

        <footer className="flex items-center justify-center gap-2 pt-5 text-xs text-zinc-700">
          <ShieldAlert className="h-3.5 w-3.5 text-emerald-700" />
          Your workspace is protected by secure sign-in.
        </footer>
      </div>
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
        className="clay-pill mt-7 inline-flex items-center gap-2 rounded-full bg-[#D4FF3F] px-6 py-3 text-sm font-semibold text-zinc-950 transition hover:bg-[#E5FF8A] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-zinc-950"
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
          className="clay-pill inline-flex items-center gap-2 rounded-full bg-[#D4FF3F] px-6 py-3 text-sm font-semibold text-zinc-950 transition hover:bg-[#E5FF8A] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-zinc-950"
        >
          Log in
          <ArrowRight className="h-4 w-4" />
        </a>
        <a
          href="/register"
          className="clay-pill inline-flex items-center gap-2 rounded-full bg-white px-6 py-3 text-sm font-semibold text-zinc-950 transition hover:bg-[#EDD0FA] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-zinc-950"
        >
          Create account
        </a>
      </div>
    </StatusPage>
  )
}
