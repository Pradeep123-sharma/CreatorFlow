import { FAQ_ITEMS } from '../../data/landingData'
import { Accordion } from '../ui/Accordion'
import { Container } from '../ui/Container'

export function FaqSection() {
  return (
    <section
      id="faq"
      className="
        clay-faq relative overflow-hidden
        border-t border-black/5
        py-20 sm:py-24 lg:py-28
        px-4
      "
    >
      <Container size="narrow">

        {/* FAQ HEADING */}
        <div className="mx-auto max-w-3xl text-center animate-fade-up">

          {/* Eyebrow */}
          <span
            className="
              inline-flex items-center justify-center
              rounded-full
              bg-[#FF7D72]
              px-4 py-1.5
              text-[10px] sm:text-xs
              font-bold uppercase tracking-[0.14em]
              text-[#171717]
              shadow-[0_5px_12px_rgba(15,15,18,0.12),inset_2px_2px_5px_rgba(255,255,255,0.4)]
            "
          >
            Questions & Clarity
          </span>

          {/* Main Heading */}
          <h2
            className="
              font-editorial
              mt-5
              text-3xl sm:text-4xl lg:text-[42px]
              leading-[1.08]
              tracking-tight
              font-normal
              text-[#0F0F12]
            "
          >
            Everything you want to know
            <br className="hidden sm:block" />

            {' '}
            <span
              className="
                italic
                underline
                decoration-[#b746eb]
                decoration-[3px]
                underline-offset-4
              "
            >
              before connecting
            </span>
          </h2>

          {/* Description */}
          <p
            className="
              mt-4
              text-sm sm:text-base
              leading-relaxed
              text-[#252525]
            "
          >
            Straightforward answers on Meta API safety,
            email capture, and pricing.
          </p>
        </div>

        {/* FAQ ACCORDION */}
        <div className="mt-9 sm:mt-10 animate-fade-up">
          <Accordion items={FAQ_ITEMS} />
        </div>

      </Container>
    </section>
  )
}
