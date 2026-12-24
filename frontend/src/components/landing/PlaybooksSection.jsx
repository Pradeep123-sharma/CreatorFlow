import { ArrowRight, Sparkles } from 'lucide-react'
import { PLAYBOOKS } from '../../data/landingData'
import { Badge } from '../ui/Badge'
import { Button } from '../ui/Button'
import { Container } from '../ui/Container'
import { SectionHeading } from '../ui/SectionHeading'

const PLAYBOOK_CARD_STYLES = {
  links: {
    card: 'bg-[#E5FF8A]',
    badge: '!bg-[#CB83E8] !border-[#CB83E8] !text-zinc-950',
  },
  resources: {
    card: 'bg-[#EDD0FA]',
    badge: '!bg-[#FF7D72] !border-[#FF7D72] !text-zinc-950',
  },
  keywords: {
    card: 'bg-[#FFB4AD]',
    badge: '!bg-[#D4FF3F] !border-[#D4FF3F] !text-zinc-950',
  },
}

export function PlaybooksSection({ onUseTemplate }) {
  return (
    <section id="playbooks" className="clay-playbooks py-16 sm:py-24">
      <Container>
        <SectionHeading
          eyebrow="1-Click Playbooks"
          title="Start with a proven"
          highlight="creator template"
          description="Every playbook ships with warm, conversational copy, organic public reply rotation, and safe Meta API pacing."
          align="left"
          action={
            <Button
              variant="primary"
              size="md"
              href="#playbook-cards"
            >
              Use Any Template Free
              <ArrowRight className="w-4 h-4" />
            </Button>
          }
          highlightClassName='italic
                    underline decoration-[#D9FF39]
                    decoration-[3px]
                    underline-offset-4'
        />

        <div id="playbook-cards" className="mt-12 grid md:grid-cols-2 lg:grid-cols-3 gap-6">
          {PLAYBOOKS.map((playbook) => {
            const style =
              PLAYBOOK_CARD_STYLES[playbook.id] ||
              PLAYBOOK_CARD_STYLES.links
            return (
              <article
                key={playbook.id}
                className={`clay-card flex flex-col justify-between rounded-[30px] border border-white/40 ${style.card} p-6 transition-transform hover:-translate-y-1`}
              >
                <div>
                  <div className="flex items-center justify-between gap-2">
                    <Badge tone={playbook.tone} className={style.badge}>
                      {playbook.tag}
                    </Badge>
                    <span className="rounded-full bg-[#EDD0FA] px-3 py-1 font-mono text-[10px] font-semibold uppercase tracking-wider text-[#0F0F12]">
                      {playbook.keyword}
                    </span>
                  </div>

                  <h3 className="mt-4 font-editorial text-2xl text-zinc-950">
                    {playbook.title}
                  </h3>
                  <p className="text-sm text-zinc-600 mt-1.5 leading-relaxed">
                    {playbook.description}
                  </p>
                </div>

                {/* Cause-and-Effect Micro Card */}
                <div className="clay-inset mt-6 space-y-2.5 rounded-[22px] border border-black/5 bg-[#F5EFF8] p-3.5">
                  <div className="flex items-center justify-between text-[11px]">
                    <span className="text-zinc-500">
                      <strong className="text-zinc-900">
                        {playbook.commenter}
                      </strong>{' '}
                      commented
                    </span>
                    <span className="px-2 py-0.5 rounded-full bg-white border border-zinc-200 font-medium text-zinc-700">
                      “{playbook.commentText}”
                    </span>
                  </div>

                  <div className="rounded-[18px] border border-black/5 bg-white p-3 shadow-[inset_3px_3px_8px_rgba(15,15,18,0.06),inset_-3px_-3px_8px_rgba(255,255,255,0.85)]">
                    <p className="text-xs font-bold text-zinc-950">
                      {playbook.dmHeadline}
                    </p>
                    <p className="text-[11px] text-zinc-500 mt-0.5">
                      {playbook.dmSub}
                    </p>
                    <div className="mt-2.5 flex items-center justify-center gap-1.5 rounded-full bg-[#D4FF3F] px-3 py-2 text-xs font-semibold text-[#0F0F12]">
                      {playbook.dmAction}
                      <ArrowRight className="w-3 h-3" />
                    </div>
                  </div>

                  {playbook.disclosure && (
                    <p className="text-[10px] text-zinc-500 leading-snug pt-0.5">
                      Note: {playbook.disclosure}
                    </p>
                  )}
                </div>
                <Button
                  variant="primary"
                  size="md"
                  onClick={() => onUseTemplate(playbook)}
                  className="mt-5 w-full"
                >
                  <Sparkles className="h-4 w-4" />
                  Use This Template
                  <ArrowRight className="h-4 w-4" />
                </Button>
              </article>
            )
          })}
        </div>
      </Container>
    </section>
  )
}
