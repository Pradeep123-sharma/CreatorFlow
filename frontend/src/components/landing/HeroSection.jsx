import { ArrowRight, ShieldCheck } from 'lucide-react'
import { Badge } from '../ui/Badge'
import { Button } from '../ui/Button'
import { Container } from '../ui/Container'
import { HeroPhonePreview } from './HeroPhonePreview'
import hero_image from '../../assets/hero_image.jpg'

export function HeroSection({ onOpenAuth }) {
  return (
    <section className="clay-hero relative overflow-hidden py-12 sm:py-16 lg:py-20">
      <Container>
        <div className="
          grid grid-cols-1
          items-center
          gap-10
          lg:grid-cols-12
          lg:gap-8
        ">

          {/* LEFT: HERO CONTENT */}
          <div className="
            flex flex-col items-center
            space-y-5
            text-center
            lg:col-span-7
            lg:items-start
            lg:text-left
          ">

            {/* TOP BADGE */}
            <Badge tone="neutral" dot>
              Meta Tech Provider • Designed for Creators, Not Engineers
            </Badge>

            {/* MAIN HEADING */}
            <h1 className="
              font-editorial
              max-w-2xl
              text-4xl
              font-normal
              leading-[1.08]
              tracking-tight
              text-zinc-950
              sm:text-5xl
              lg:text-[64px]
              xl:text-[72px]
            ">
              Instagram DMs
              <br />
              that respond
              <br />
              <span className="clay-headline-mark italic">
                automatically
              </span>.
            </h1>

            {/* DESCRIPTION */}
            <p className="
              max-w-xl
              text-sm
              leading-relaxed
              text-zinc-800
              sm:text-base
              lg:text-lg
            ">
              Connect your Instagram account and create keyword-based DM replies
              for your posts. Start a simple automation without complex flowcharts.
            </p>

            {/* CTA BUTTONS */}
            <div className="
              flex w-full
              flex-col
              gap-3
              pt-1
              sm:w-auto
              sm:flex-row
            ">
              <Button
                variant="primary"
                size="lg"
                onClick={() => onOpenAuth('signup')}
              >
                Connect Instagram Free
                <ArrowRight className="h-4 w-4" />
              </Button>

              <Button
                variant="secondary"
                size="lg"
                href="#playbooks"
              >
                Explore 1-Click Playbooks
              </Button>
            </div>

            {/* DECORATIVE IMAGE + TRUST BADGE */}
            <div className="
              flex flex-col
              items-center
              gap-4
              pt-3
              sm:flex-row
              sm:gap-5
              lg:items-center
            ">

              {/* EXISTING DOWNLOADED IMAGE */}
              <div className="
                flex h-[92px] w-[142px]
                shrink-0 items-center justify-center
                overflow-hidden
                rounded-[10px]
                border-[5px] border-white/70
                bg-[#EDD0FA]/70
                shadow-[0_12px_22px_rgba(15,15,18,0.16),inset_3px_3px_8px_rgba(255,255,255,0.6)]
                sm:h-[100px] sm:w-[150px]
              ">
                <img
                  src={hero_image}
                  alt="Instagram DM automation illustration"
                  className="h-full w-full object-contain p-2"
                  loading="eager"
                />
              </div>

              {/* META TRUST BADGE */}
              <div className="
                inline-flex items-center gap-2
                rounded-full
                border border-white/60
                bg-[#EDD0FA]
                px-4 py-2.5
                text-xs font-semibold
                text-zinc-950
                shadow-[0_8px_16px_rgba(15,15,18,0.12),inset_2px_2px_5px_rgba(255,255,255,0.65)]
              ">
                <ShieldCheck className="h-3.5 w-3.5 text-red-600" />
                Official Meta Graph API
              </div>

            </div>
          </div>

          {/* RIGHT: INTERACTIVE PHONE PREVIEW */}
          <div className="
            clay-hero-visual
            flex justify-center
            lg:col-span-5
            lg:justify-end
          ">
            <HeroPhonePreview />
          </div>

        </div>
      </Container>
    </section>
  )
}