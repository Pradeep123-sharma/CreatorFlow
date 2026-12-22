import { ArrowRight, ShieldCheck } from 'lucide-react'
import { Button } from '../ui/Button'
import { Container } from '../ui/Container'

export function FinalCtaSection({ onOpenAuth }) {
  return (
    <section id="cta" className="clay-cta py-16 sm:py-24">
      <Container>
        <div className="clay-card relative overflow-hidden rounded-[36px] border border-black/10 bg-[#CB83E8] px-6 py-14 text-center text-[#0F0F12] sm:px-12 sm:py-20">
          <div className="max-w-2xl mx-auto space-y-6 relative z-10">
            <span className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-emerald-500/15 border border-emerald-400/25 text-xs font-medium text-emerald-300">
              <span className="w-1.5 h-1.5 rounded-full bg-emerald-400" />
              Connect your Instagram account
            </span>

            <h2 className="font-editorial text-4xl sm:text-6xl tracking-tight leading-[1.04] font-normal">
              Turn an Instagram comment into{' '}
              <span className="italic text-emerald-300">an automated DM</span>.
            </h2>

            <p className="text-sm sm:text-base text-zinc-300 max-w-lg mx-auto leading-relaxed">
              Set up keyword-based DM replies for your connected posts and review
              successful deliveries in one workspace.
            </p>

            <div className="flex flex-col sm:flex-row justify-center gap-3 pt-2">
              <Button
                variant="light"
                size="lg"
                onClick={() => onOpenAuth('signup')}
              >
                Connect Instagram Free
                <ArrowRight className="w-4 h-4" />
              </Button>
            </div>

            <div className="pt-6 flex flex-wrap items-center justify-center gap-6 text-xs text-[#9e0202]">
              <span className="inline-flex items-center gap-1.5">
                <ShieldCheck className="w-3.5 h-3.5 text-emerald-400" />
                Meta Tech Provider
              </span>
              <span>No credit card required</span>
            </div>
          </div>
        </div>
      </Container>
    </section>
  )
}
