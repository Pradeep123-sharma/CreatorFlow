import { useEffect } from 'react'
import { BrandLogo } from '../components/ui/BrandLogo'
import { Container } from '../components/ui/Container'

const legalMetadata = {
  privacy: {
    title: 'Privacy Policy',
    eyebrow: 'Privacy',
  },
  terms: {
    title: 'Terms of Service',
    eyebrow: 'Terms',
  },
  removal: {
    title: 'Data Removal',
    eyebrow: 'Data rights',
  },
}

function LegalPage({ kind, children }) {
  const metadata = legalMetadata[kind]

  useEffect(() => {
    document.title = `${metadata.title} | Influexa`
  }, [metadata])

  return (
    <div className="clay-auth relative isolate min-h-screen overflow-hidden text-zinc-900">
      <div aria-hidden="true" className="pointer-events-none fixed inset-0 z-0 overflow-hidden">
        <span className="clay-auth-orb absolute -top-6 left-1/4 h-28 w-28 rounded-full bg-[#D4FF3F]/90 opacity-80" />
        <span className="clay-auth-orb absolute bottom-10 -left-10 h-36 w-36 rounded-full bg-[#FF7D72]/90 opacity-85" />
        <span className="clay-auth-orb absolute right-8 top-1/3 h-24 w-24 rounded-full bg-[#EDD0FA]/95 opacity-80" />
      </div>
      <div className="relative z-10">
        <header className="border-b border-black/5 bg-white/40 backdrop-blur-xl">
          <Container className="flex items-center justify-between py-5">
            <BrandLogo />
            <a href="/" className="clay-pill rounded-full bg-white px-5 py-2.5 text-sm font-semibold text-zinc-950 transition hover:bg-[#E5FF8A]">
              Back to home
            </a>
          </Container>
        </header>
        <main className="py-12 sm:py-16">
          <Container>
            <article className="clay-auth-card mx-auto max-w-3xl p-6 sm:p-10 sm:py-12">
              <p className="text-xs font-semibold uppercase tracking-[0.16em] text-emerald-800">{metadata.eyebrow}</p>
              <h1 className="mt-3 font-editorial text-4xl text-zinc-950 sm:text-5xl">{metadata.title}</h1>
              <div className="mt-8 space-y-8 text-[15px] leading-7 text-zinc-700">{children}</div>
            </article>
          </Container>
        </main>
      </div>
    </div>
  )
}

export function PrivacyPolicyPage() {
  return (
    <LegalPage kind="privacy">
      <section>
        <h2 className="text-xl font-bold text-zinc-950">Application data</h2>
        <p>Influexa/CreatorFlow provides Instagram comment and direct-message automation. The application stores account-linked workspace data, automation rules, delivery records, and account authentication state needed to operate the service.</p>
      </section>
      <section>
        <h2 className="text-xl font-bold text-zinc-950">Instagram information</h2>
        <p>When you connect an Instagram account, we process account identifiers, usernames, OAuth token state, comment events, and delivery status returned by or associated with Meta/Instagram APIs. The app does not require your Instagram password.</p>
      </section>
      <section>
        <h2 className="text-xl font-bold text-zinc-950">Browser storage</h2>
        <p>Some dashboard preferences and message templates are stored in browser local storage for the signed-in workspace. This is separate from automation rules and delivery records stored by the backend.</p>
      </section>
      <section>
        <h2 className="text-xl font-bold text-zinc-950">Questions and changes</h2>
        <p>For privacy questions or a request review, contact <strong>[OWNER PRIVACY EMAIL PLACEHOLDER]</strong>. The project owner should replace this placeholder and confirm approved retention and deletion practices before production use.</p>
      </section>
    </LegalPage>
  )
}

export function TermsOfServicePage() {
  return (
    <LegalPage kind="terms">
      <section>
        <h2 className="text-xl font-bold text-zinc-950">Using the service</h2>
        <p>CreatorFlow/Influexa lets authorized workspace users manage Instagram comment automations and private reply deliveries. You are responsible for your content, audience communications, and compliance with Instagram and Meta platform terms.</p>
      </section>
      <section>
        <h2 className="text-xl font-bold text-zinc-950">Account access</h2>
        <p>Keep workspace credentials secure and use the service only for accounts you are authorized to manage. Instagram passwords are never requested or stored by this application.</p>
      </section>
      <section>
        <h2 className="text-xl font-bold text-zinc-950">Availability and changes</h2>
        <p>Features and integrations may change as platform APIs evolve. Preview-only features must not be considered delivered until the relevant backend integration is complete.</p>
      </section>
      <section>
        <h2 className="text-xl font-bold text-zinc-950">Legal terms</h2>
        <p>Business terms, governing law, and warranty or liability details are <strong>[OWNER LEGAL REVIEW PLACEHOLDER]</strong> and require review before relying on this page as a complete legal agreement.</p>
      </section>
    </LegalPage>
  )
}

export function DataRemovalPage() {
  return (
    <LegalPage kind="removal">
      <section>
        <h2 className="text-xl font-bold text-zinc-950">Submit a deletion request</h2>
        <p>Send a deletion request to <strong>[OWNER DATA REQUEST EMAIL PLACEHOLDER]</strong>. Include the Instagram username, workspace email, and the Instagram/Meta account identifier if available.</p>
      </section>
      <section>
        <h2 className="text-xl font-bold text-zinc-950">What may be removed</h2>
        <p>A request may involve automation rules, connected account records, webhook and delivery records, locally stored workspace preferences, and Instagram OAuth authorization state. A specific deletion workflow is not currently implemented in the backend, so requests require manual verification by the project owner.</p>
      </section>
      <section>
        <h2 className="text-xl font-bold text-zinc-950">Disconnect in the dashboard</h2>
        <p>Connected accounts can also be disconnected from the Accounts screen. Disconnecting removes the application link within the existing account workflow, but it does not by itself guarantee deletion of all historical records.</p>
      </section>
      <section>
        <h2 className="text-xl font-bold text-zinc-950">Identity verification</h2>
        <p>Requests may require verification that you control the workspace or connected Instagram account. <strong>[OWNER VERIFICATION PROCESS PLACEHOLDER]</strong></p>
      </section>
    </LegalPage>
  )
}
