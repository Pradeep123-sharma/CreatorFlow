import { ArrowRight, ShieldCheck, Star } from 'lucide-react'
import { Button } from '../ui/Button'
import { Container } from '../ui/Container'

export function FinalCtaSection({ onOpenAuth }) {
  return (
    <section id="cta" className="py-16 sm:py-24 bg-white">
      <Container>
        <div className="rounded-[36px] bg-zinc-900 text-[#F7F4EE] px-6 py-14 sm:px-12 sm:py-20 text-center shadow-xl relative overflow-hidden">
          <div className="max-w-2xl mx-auto space-y-6 relative z-10">
            <span className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-emerald-500/15 border border-emerald-400/25 text-xs font-medium text-emerald-300">
              <span className="w-1.5 h-1.5 rounded-full bg-emerald-400" />
              Ready in 90 seconds &bull; Free tier included
            </span>

            <h2 className="font-editorial text-4xl sm:text-6xl tracking-tight leading-[1.04] font-normal">
              Turn your next Reel into{' '}
              <span className="italic text-emerald-300">warm DMs</span>, leads
              &amp; sales.
            </h2>

            <p className="text-sm sm:text-base text-zinc-300 max-w-lg mx-auto leading-relaxed">
              Join thousands of creators and boutique brands using Influexa to
              reply faster, own their email list, and keep their editorial voice.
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
              <Button
                variant="ghost"
                size="lg"
                href="#pricing"
                className="text-zinc-200 hover:text-white hover:bg-white/10 border border-zinc-700"
              >
                Compare Plans
              </Button>
            </div>

            <div className="pt-6 flex flex-wrap items-center justify-center gap-6 text-xs text-zinc-400">
              <span className="inline-flex items-center gap-1.5">
                <ShieldCheck className="w-3.5 h-3.5 text-emerald-400" />
                Meta Tech Provider
              </span>
              <span className="inline-flex items-center gap-1.5">
                <Star className="w-3.5 h-3.5 fill-emerald-400 text-emerald-400" />
                4.9/5 Creator Rating
              </span>
              <span>No credit card required</span>
            </div>
          </div>
        </div>
      </Container>
    </section>
  )
}
