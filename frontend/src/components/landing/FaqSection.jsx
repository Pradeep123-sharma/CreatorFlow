import { FAQ_ITEMS } from '../../data/landingData'
import { Accordion } from '../ui/Accordion'
import { Container } from '../ui/Container'
import { SectionHeading } from '../ui/SectionHeading'

export function FaqSection() {
  return (
    <section
      id="faq"
      className="clay-faq border-t border-black/10 py-16 sm:py-24"
    >
      <Container size="narrow">
        <SectionHeading
          eyebrow="Questions & Clarity"
          title="Everything you want to know"
          highlight="before connecting"
          description="Straightforward answers on Meta API safety, email capture, and pricing."
        />

        <div className="mt-10">
          <Accordion items={FAQ_ITEMS} />
        </div>
      </Container>
    </section>
  )
}
