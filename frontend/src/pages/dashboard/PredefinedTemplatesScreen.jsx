import { ArrowRight, Sparkles } from 'lucide-react'
import { PLAYBOOKS } from '../../data/landingData'
import { Badge } from '../../components/ui/Badge'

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

export function PredefinedTemplatesScreen({ onUseTemplate }) {
  return (
    <div className="space-y-8">
      <header>
        <p className="text-xs font-bold uppercase tracking-[0.16em] text-emerald-800">
          Ready-made automations
        </p>
        <h1 className="mt-2 font-editorial text-4xl text-zinc-950 sm:text-5xl">
          Predefined Templates
        </h1>
        <p className="mt-3 max-w-2xl text-sm leading-6 text-zinc-600">
          Choose a starting point and customize it for your Instagram audience.
        </p>
      </header>

      <div className="grid gap-5 md:grid-cols-2 xl:grid-cols-3">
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
                  <Badge
                    tone={playbook.tone}
                    className={style.badge}
                  >
                    {playbook.tag}
                  </Badge>

                  <span className="rounded-full bg-[#EDD0FA] px-3 py-1 font-mono text-[10px] font-semibold uppercase tracking-wider text-[#0F0F12]">
                    {playbook.keyword}
                  </span>
                </div>

                <h2 className="mt-4 font-editorial text-2xl text-zinc-950">
                  {playbook.title}
                </h2>

                <p className="mt-1.5 text-sm leading-relaxed text-zinc-600">
                  {playbook.description}
                </p>
              </div>

              <div className="clay-inset mt-6 space-y-2.5 rounded-[22px] border border-black/5 bg-[#F5EFF8] p-3.5">
                <div className="flex items-center justify-between gap-2 text-[11px]">
                  <span className="text-zinc-500">
                    <strong className="text-zinc-900">
                      {playbook.commenter}
                    </strong>{' '}
                    commented
                  </span>

                  <span className="rounded-full border border-zinc-200 bg-white px-2 py-0.5 font-medium text-zinc-700">
                    “{playbook.commentText}”
                  </span>
                </div>

                <div className="rounded-[18px] border border-black/5 bg-white p-3 shadow-[inset_3px_3px_8px_rgba(15,15,18,0.06),inset_-3px_-3px_8px_rgba(255,255,255,0.85)]">
                  <p className="text-xs font-bold text-zinc-950">
                    {playbook.dmHeadline}
                  </p>

                  <p className="mt-0.5 text-[11px] text-zinc-500">
                    {playbook.dmSub}
                  </p>

                  <div className="mt-2.5 flex items-center justify-center gap-1.5 rounded-full bg-[#D4FF3F] px-3 py-2 text-xs font-semibold text-[#0F0F12]">
                    {playbook.dmAction}
                    <ArrowRight className="h-3 w-3" />
                  </div>
                </div>
              </div>

              <button
                type="button"
                onClick={() => onUseTemplate(playbook)}
                className="mt-5 inline-flex w-full items-center justify-center gap-2 rounded-full bg-[#D4FF3F] px-4 py-3 text-sm font-semibold text-[#0F0F12] shadow-[0_8px_18px_rgba(15,15,18,0.12)] transition hover:bg-[#c9f52d] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-700"
              >
                <Sparkles className="h-4 w-4" />
                Use This Template
                <ArrowRight className="h-4 w-4" />
              </button>
            </article>
          )
        })}
      </div>
    </div>
  )
}
