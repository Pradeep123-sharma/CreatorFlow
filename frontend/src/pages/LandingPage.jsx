import { useEffect } from 'react'
import { Footer } from '../components/layout/Footer'
import { Navbar } from '../components/layout/Navbar'
import { FaqSection } from '../components/landing/FaqSection'
import { FinalCtaSection } from '../components/landing/FinalCtaSection'
import { HeroSection } from '../components/landing/HeroSection'
import { PlaybooksSection } from '../components/landing/PlaybooksSection'
import { PricingSection } from '../components/landing/PricingSection'
import { TriggersSection } from '../components/landing/TriggersSection'
import { ContactSection } from '../components/landing/ContactSection'
import {
  clearPendingPlaybook,
  setPendingPlaybookId,
} from '../data/playbookTemplateStorage'

export function LandingPage() {
  useEffect(() => {
    clearPendingPlaybook()
  }, [])

  const handleOpenAuth = (mode = 'signup') => {
    window.location.assign(mode === 'login' ? '/login' : '/register')
  }

  const handleUseTemplate = (template) => {
    setPendingPlaybookId(template.id)
    window.location.assign('/dashboard/automation-builder')
  }

  return (
    <div className="clay-landing min-h-screen flex flex-col text-zinc-900">
      <Navbar onOpenAuth={handleOpenAuth} />

      <main className="flex-1">
        <HeroSection onOpenAuth={handleOpenAuth} />
        <TriggersSection />
        <PlaybooksSection onUseTemplate={handleUseTemplate} />
        <PricingSection onOpenAuth={handleOpenAuth} />
        <FaqSection />
        <FinalCtaSection onOpenAuth={handleOpenAuth} />
        <ContactSection />
      </main>

      <Footer />
    </div>
  )
}
