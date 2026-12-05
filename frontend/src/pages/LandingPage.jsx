import { Footer } from '../components/layout/Footer'
import { Navbar } from '../components/layout/Navbar'
import { AudienceSection } from '../components/landing/AudienceSection'
import { CapabilitiesSection } from '../components/landing/CapabilitiesSection'
import { ComparisonSection } from '../components/landing/ComparisonSection'
import { FaqSection } from '../components/landing/FaqSection'
import { FinalCtaSection } from '../components/landing/FinalCtaSection'
import { HeroSection } from '../components/landing/HeroSection'
import { HowItWorksSection } from '../components/landing/HowItWorksSection'
import { PlaybooksSection } from '../components/landing/PlaybooksSection'
import { PricingSection } from '../components/landing/PricingSection'
import { StoriesSection } from '../components/landing/StoriesSection'
import { TriggersSection } from '../components/landing/TriggersSection'

export function LandingPage() {
  const handleOpenAuth = (mode = 'signup') => {
    window.location.assign(mode === 'login' ? '/login' : '/register')
  }

  return (
    <div className="min-h-screen flex flex-col bg-[#F7F4EE] text-zinc-900">
      <Navbar onOpenAuth={handleOpenAuth} />

      <main className="flex-1">
        <HeroSection onOpenAuth={handleOpenAuth} />
        <TriggersSection />
        <PlaybooksSection onOpenAuth={handleOpenAuth} />
        <AudienceSection />
        <HowItWorksSection onOpenAuth={handleOpenAuth} />
        <ComparisonSection />
        <CapabilitiesSection />
        <StoriesSection />
        <PricingSection onOpenAuth={handleOpenAuth} />
        <FaqSection />
        <FinalCtaSection onOpenAuth={handleOpenAuth} />
      </main>

      <Footer />
    </div>
  )
}
