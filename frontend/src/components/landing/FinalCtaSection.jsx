import { ArrowRight, ShieldCheck } from 'lucide-react'
import { Button } from '../ui/Button'
import { Container } from '../ui/Container'
import messaging_image from '../../assets/messaging_image.jpg'

export function FinalCtaSection({ onOpenAuth }) {
  return (
    <section
      id="cta"
      className="clay-cta relative overflow-hidden px-4 py-10 sm:px-6 sm:py-14 lg:px-8 lg:py-16"
    >
      <Container>
        <div
          className="
            relative overflow-hidden
            rounded-[30px] sm:rounded-[38px]
            border border-white/40
            bg-[#FFB4AC]
            px-6 py-12
            sm:px-10 sm:py-14
            lg:px-12 lg:py-16
            shadow-[inset_5px_5px_12px_rgba(255,255,255,0.55),inset_-5px_-5px_14px_rgba(180,90,90,0.12),0_18px_35px_rgba(80,30,80,0.12)]
          "
        >
          <div className="grid grid-cols-1 lg:grid-cols-[1.4fr_0.9fr] items-center gap-10 lg:gap-12">

            {/* LEFT CONTENT */}
            <div className="relative z-10 flex flex-col items-start">

              {/* Instagram Connection Badge */}
              <span
                className="
                  inline-flex items-center gap-2
                  rounded-full
                  bg-[#D9FF39]
                  px-4 py-2
                  text-xs sm:text-sm font-medium text-black
                  shadow-[3px_4px_10px_rgba(0,0,0,0.12)]
                "
              >
                <span className="h-2.5 w-2.5 rounded-full bg-[#F04444]" />
                Connect your Instagram account
              </span>

              {/* Heading */}
              <h2
                className="
                  font-editorial
                  mt-7
                  max-w-2xl
                  text-4xl
                  leading-[1.08]
                  tracking-tight
                  text-[#0F0F12]
                  sm:text-5xl
                  lg:text-[48px]
                  xl:text-[54px]
                "
              >
                Turn an Instagram comment into{' '}
                <span
                  className="
                    italic
                    underline decoration-[#D9FF39]
                    decoration-[3px]
                    underline-offset-4
                  "
                >
                  an automated DM.
                </span>
              </h2>

              {/* Description */}
              <p
                className="
                  mt-6
                  max-w-xl
                  text-base sm:text-lg
                  leading-relaxed
                  text-[#171717]
                "
              >
                Set up keyword-based DM replies for your connected posts and
                review successful deliveries in one workspace.
              </p>

              {/* CTA BUTTON */}
              <div className="mt-7">
                <Button
                  variant="light"
                  size="lg"
                  onClick={() => onOpenAuth('signup')}
                >
                  Connect Instagram Free
                  <ArrowRight className="h-4 w-4" />
                </Button>
              </div>

              {/* TRUST INDICATORS */}
              <div
                className="
                  mt-8
                  flex flex-wrap items-center
                  gap-x-7 gap-y-3
                  text-sm text-[#171717]
                "
              >
                <span className="inline-flex items-center gap-2">
                  <ShieldCheck className="h-4 w-4 text-[#171717]" />
                  Meta Tech Provider
                </span>

                <span>No credit card required</span>
              </div>
            </div>

            {/* RIGHT IMAGE */}
            <div className="relative flex items-center justify-center lg:justify-end">

              {/* Decorative background glow */}
              <div
                className="
                  absolute
                  h-56 w-56 sm:h-72 sm:w-72
                  rounded-full
                  bg-[#F6D2FF]/50
                  blur-3xl
                "
              />

              {/* Illustration Frame */}
              <div
                className="
                  relative z-10
                  w-full max-w-[390px]
                  overflow-hidden
                  rounded-[28px] sm:rounded-[36px]
                  border-[8px] sm:border-[10px]
                  border-[#F0D9FF]
                  bg-[#F0D9FF]
                  shadow-[0_15px_30px_rgba(80,30,80,0.18)]
                "
              >
                <img
                  src={messaging_image}
                  alt="Creative illustration of an automated direct message"
                  className="
                    block
                    aspect-4/3
                    w-full
                    object-cover
                    rounded-[18px] sm:rounded-[25px]
                  "
                  loading="lazy"
                />
              </div>
            </div>

          </div>
        </div>
      </Container>
    </section>
  )
}
