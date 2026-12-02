import { ArrowRight } from 'lucide-react'
import { HOW_IT_WORKS_STEPS } from '../../data/landingData'
import { Button } from '../ui/Button'
import { Container } from '../ui/Container'
import { SectionHeading } from '../ui/SectionHeading'

export function HowItWorksSection({ onOpenAuth }) {
  return (
    <section className="py-16 sm:py-24">
      <Container>
        <SectionHeading
          eyebrow="90-Second Onboarding"
          title="Go live in three"
          highlight="effortless steps"
          description="If you can write an Instagram caption, you can build an Influexa automation. No visual spaghetti or engineering degree required."
          align="left"
          action={
            <Button
              variant="primary"
              size="md"
              onClick={() => onOpenAuth('signup')}
            >
              Connect Instagram Free
              <ArrowRight className="w-4 h-4" />
            </Button>
          }
        />

        <div className="mt-12 grid md:grid-cols-3 gap-6">
          {HOW_IT_WORKS_STEPS.map((item) => (
            <div
              key={item.step}
              className="rounded-3xl bg-white border border-zinc-200 p-7 flex flex-col justify-between shadow-xs"
            >
              <div>
                <div className="flex items-center justify-between">
                  <span className="font-editorial text-4xl text-emerald-700">
                    {item.step}
                  </span>
                  <span className="text-[11px] font-semibold px-2.5 py-1 rounded-full bg-[#F7F4EE] border border-zinc-200 text-zinc-700">
                    {item.meta}
                  </span>
                </div>
                <h3 className="font-bold text-lg text-zinc-950 mt-5">
                  {item.title}
                </h3>
                <p className="text-sm text-zinc-600 mt-2 leading-relaxed">
                  {item.description}
                </p>
              </div>

              <div className="mt-6 pt-4 border-t border-zinc-100 flex items-center justify-between text-xs text-zinc-500 font-medium">
                <span>Step {item.step}</span>
                <span className="text-emerald-700 font-semibold">Ready</span>
              </div>
            </div>
          ))}
        </div>
      </Container>
    </section>
  )
}
