import { ArrowRight, ShieldCheck } from 'lucide-react'
import { Badge } from '../ui/Badge'
import { Button } from '../ui/Button'
import { Container } from '../ui/Container'
import { HeroPhonePreview } from './HeroPhonePreview'

export function HeroSection({ onOpenAuth }) {
  return (
    <section className="clay-hero relative overflow-hidden py-12 sm:py-20 lg:py-24">
      <Container>
        <div className="grid lg:grid-cols-12 gap-12 lg:gap-10 items-center">
          {/* Left Editorial Copy */}
          <div className="lg:col-span-7 space-y-6 text-center lg:text-left">
            <Badge tone="neutral" dot>
              Meta Tech Provider &bull; Designed for Creators, Not Engineers
            </Badge>

            <h1 className="font-editorial text-5xl font-normal leading-[1.01] tracking-tight text-zinc-950 sm:text-6xl lg:text-[72px]">
              Instagram DMs that respond{' '}
              <span className="clay-headline-mark italic text-emerald-700">automatically</span>.
            </h1>

            <p className="text-base sm:text-lg text-zinc-600 max-w-xl mx-auto lg:mx-0 leading-relaxed">
              Connect your Instagram account and create keyword-based DM replies
              for your posts. Start a simple automation without complex flowcharts.
            </p>

            <div className="flex flex-col sm:flex-row gap-3 justify-center lg:justify-start pt-1">
              <Button
                variant="primary"
                size="lg"
                onClick={() => onOpenAuth('signup')}
              >
                Connect Instagram Free
                <ArrowRight className="w-4 h-4" />
              </Button>
              <Button variant="secondary" size="lg" href="#playbooks">
                Explore 1-Click Playbooks
              </Button>
            </div>

            {/* Trust Strip */}
            <div className="pt-5 border-t border-zinc-200/80 flex flex-wrap items-center justify-center lg:justify-start gap-x-6 gap-y-3 text-xs text-zinc-600 font-medium">
              <span className="inline-flex items-center gap-1.5">
                <ShieldCheck className="w-3.5 h-3.5 text-emerald-700" />
                Official Meta Graph API
              </span>
            </div>
          </div>

          {/* Right Interactive iPhone DM Studio */}
          <div className="clay-hero-visual lg:col-span-5">
            <HeroPhonePreview />
          </div>
        </div>
      </Container>
    </section>
  )
}
