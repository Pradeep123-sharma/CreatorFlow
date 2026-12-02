import { CREATOR_STORIES } from '../../data/landingData'
import { Container } from '../ui/Container'
import { SectionHeading } from '../ui/SectionHeading'

export function StoriesSection() {
  return (
    <section
      id="stories"
      className="py-16 sm:py-24 bg-white border-y border-zinc-200"
    >
      <Container>
        <SectionHeading
          eyebrow="Creator Stories"
          title="Why creators switch from"
          highlight="cluttered tools"
          description="Quiet design, fast setup, and measurable clicks across thousands of creator-led brands."
        />

        <div className="mt-12 grid md:grid-cols-3 gap-6">
          {CREATOR_STORIES.map((story) => (
            <blockquote
              key={story.name}
              className="rounded-3xl bg-[#F7F4EE] border border-zinc-200 p-7 flex flex-col justify-between"
            >
              <p className="text-sm sm:text-base text-zinc-800 leading-relaxed">
                {story.quote}
              </p>

              <footer className="mt-6 pt-4 border-t border-zinc-200/90 flex items-center justify-between gap-2 text-xs">
                <div>
                  <p className="font-bold text-zinc-950">{story.name}</p>
                  <p className="text-zinc-500 mt-0.5">{story.role}</p>
                </div>
                <span className="px-2.5 py-1 rounded-full bg-white border border-zinc-200 text-emerald-700 font-semibold shrink-0">
                  {story.outcome}
                </span>
              </footer>
            </blockquote>
          ))}
        </div>
      </Container>
    </section>
  )
}
