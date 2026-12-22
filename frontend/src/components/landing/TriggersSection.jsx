import { Clapperboard, Image, MessageCircle, Sparkles } from 'lucide-react'
import { TRIGGER_SURFACES } from '../../data/landingData'
import { Container } from '../ui/Container'
import { SectionHeading } from '../ui/SectionHeading'

const SURFACE_ICONS = {
  reels: Clapperboard,
  posts: Image,
  stories: Sparkles,
  dms: MessageCircle,
}

export function TriggersSection() {
  return (
    <section id="triggers" className="clay-triggers border-y border-black/10 py-16 sm:py-24">
      <Container>
        <SectionHeading
          eyebrow="Every Entry Point"
          title="Auto-reply wherever followers"
          highlight="ask for your link"
          description="Attach an editorial DM reply to a single Reel, a carousel post, your Stories, or direct messages—built cleanly on Meta’s official API."
          align="left"
        />

        <div className="mt-12 grid sm:grid-cols-2 lg:grid-cols-4 gap-5">
          {TRIGGER_SURFACES.map((item) => {
            const Icon = SURFACE_ICONS[item.id] || MessageCircle
            return (
              <article
                key={item.id}
                className="clay-card group flex flex-col justify-between rounded-[28px] border border-black/5 bg-white/80 p-6 transition-transform hover:-translate-y-1"
              >
                <div>
                  <div className="flex items-center justify-between gap-2">
                    <span className="w-9 h-9 rounded-2xl bg-white border border-zinc-200 flex items-center justify-center text-zinc-900">
                      <Icon className="w-4 h-4" />
                    </span>
                    <span className="font-mono text-[10px] font-semibold px-2.5 py-1 rounded-full bg-white border border-zinc-200 text-emerald-700">
                      {item.keyword}
                    </span>
                  </div>

                  <p className="text-[11px] font-semibold uppercase tracking-wider text-zinc-500 mt-5">
                    {item.surface}
                  </p>
                  <h3 className="font-bold text-base text-zinc-950 mt-1">
                    {item.title}
                  </h3>
                  <p className="text-xs text-zinc-600 mt-2 leading-relaxed">
                    {item.description}
                  </p>
                </div>

                {/* Micro Trigger Preview */}
                <div className="mt-6 rounded-2xl bg-white border border-zinc-200/90 p-3 space-y-1.5">
                  <div className="flex items-center justify-between text-[11px]">
                    <span className="font-semibold text-zinc-900">
                      {item.previewUser}
                    </span>
                    <span className="text-emerald-700 font-medium">Matched</span>
                  </div>
                  <p className="text-[11px] text-zinc-600 leading-snug">
                    “{item.previewReply}”
                  </p>
                </div>
              </article>
            )
          })}
        </div>
      </Container>
    </section>
  )
}
