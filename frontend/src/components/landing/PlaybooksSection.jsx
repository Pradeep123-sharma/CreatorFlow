import { useState } from 'react'
import { ArrowRight, Check } from 'lucide-react'
import { PLAYBOOKS } from '../../data/landingData'
import { Badge } from '../ui/Badge'
import { Button } from '../ui/Button'
import { Container } from '../ui/Container'
import { SectionHeading } from '../ui/SectionHeading'

export function PlaybooksSection({ onOpenAuth }) {
  const [testedIds, setTestedIds] = useState({})

  const toggleTest = (id) => {
    setTestedIds((prev) => ({ ...prev, [id]: !prev[id] }))
  }

  return (
    <section id="playbooks" className="py-16 sm:py-24">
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
              onClick={() => onOpenAuth('signup')}
            >
              Use Any Template Free
              <ArrowRight className="w-4 h-4" />
            </Button>
          }
        />

        <div className="mt-12 grid md:grid-cols-2 lg:grid-cols-3 gap-6">
          {PLAYBOOKS.map((playbook) => {
            const isTested = Boolean(testedIds[playbook.id])
            return (
              <article
                key={playbook.id}
                className="rounded-3xl bg-white border border-zinc-200 p-6 shadow-xs flex flex-col justify-between hover:border-zinc-400 transition-all"
              >
                <div>
                  <div className="flex items-center justify-between gap-2">
                    <Badge tone={playbook.tone}>{playbook.tag}</Badge>
                    <span className="font-mono text-[11px] font-semibold text-zinc-500">
                      Trigger: {playbook.keyword}
                    </span>
                  </div>

                  <h3 className="font-bold text-lg text-zinc-950 mt-4">
                    {playbook.title}
                  </h3>
                  <p className="text-sm text-zinc-600 mt-1.5 leading-relaxed">
                    {playbook.description}
                  </p>
                </div>

                {/* Cause-and-Effect Micro Card */}
                <div className="mt-6 rounded-2xl bg-[#FAF9F6] border border-zinc-200/90 p-3.5 space-y-2.5">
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

                  <div className="rounded-xl bg-white border border-zinc-200 p-3">
                    <p className="text-xs font-bold text-zinc-950">
                      {playbook.dmHeadline}
                    </p>
                    <p className="text-[11px] text-zinc-500 mt-0.5">
                      {playbook.dmSub}
                    </p>
                    <button
                      type="button"
                      onClick={() => toggleTest(playbook.id)}
                      className={`mt-2.5 w-full py-1.5 px-3 rounded-lg text-xs font-semibold flex items-center justify-center gap-1.5 transition-colors ${
                        isTested
                          ? 'bg-emerald-700 text-white'
                          : 'bg-zinc-900 text-[#F7F4EE] hover:bg-zinc-800'
                      }`}
                    >
                      {isTested ? (
                        <>
                          <Check className="w-3.5 h-3.5" />
                          Flow Preview Triggered
                        </>
                      ) : (
                        <>
                          {playbook.dmAction}
                          <ArrowRight className="w-3 h-3" />
                        </>
                      )}
                    </button>
                  </div>

                  {playbook.disclosure && (
                    <p className="text-[10px] text-zinc-500 leading-snug pt-0.5">
                      Note: {playbook.disclosure}
                    </p>
                  )}
                </div>
              </article>
            )
          })}
        </div>
      </Container>
    </section>
  )
}
