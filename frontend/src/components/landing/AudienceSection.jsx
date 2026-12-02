import { useState } from 'react'
import { Check, Layers, ShoppingBag, Sparkles } from 'lucide-react'
import { AUDIENCE_PERSONAS, NICHES } from '../../data/landingData'
import { Container } from '../ui/Container'
import { SectionHeading } from '../ui/SectionHeading'

const PERSONA_ICONS = {
  creators: Sparkles,
  brands: ShoppingBag,
  agencies: Layers,
}

export function AudienceSection() {
  const [activePersona, setActivePersona] = useState(AUDIENCE_PERSONAS[0].id)
  const [selectedNiche, setSelectedNiche] = useState(NICHES[0])

  const persona =
    AUDIENCE_PERSONAS.find((p) => p.id === activePersona) ||
    AUDIENCE_PERSONAS[0]

  return (
    <section
      id="audience"
      className="py-16 sm:py-24 bg-white border-y border-zinc-200"
    >
      <Container>
        <SectionHeading
          eyebrow="Built for Your Workflow"
          title="Calm automation for creators,"
          highlight="brands & studios"
          description="Switch perspectives to see how Influexa adapts—from solo digital creators to multi-client agencies."
        />

        {/* Segmented Persona Switcher */}
        <div className="mt-8 flex justify-center">
          <div
            role="tablist"
            aria-label="Audience personas"
            className="inline-flex flex-wrap justify-center gap-1.5 p-1.5 rounded-full bg-[#F7F4EE] border border-zinc-200"
          >
            {AUDIENCE_PERSONAS.map((item) => {
              const Icon = PERSONA_ICONS[item.id] || Sparkles
              const isActive = item.id === persona.id
              return (
                <button
                  key={item.id}
                  role="tab"
                  type="button"
                  aria-selected={isActive}
                  onClick={() => setActivePersona(item.id)}
                  className={`inline-flex items-center gap-2 px-4 py-2 rounded-full text-xs sm:text-sm font-semibold transition-all ${
                    isActive
                      ? 'bg-zinc-900 text-[#F7F4EE] shadow-xs'
                      : 'text-zinc-600 hover:text-zinc-950'
                  }`}
                >
                  <Icon className="w-3.5 h-3.5" />
                  {item.label}
                </button>
              )
            })}
          </div>
        </div>

        {/* Active Persona Showcase Card */}
        <div
          key={persona.id}
          className="mt-10 rounded-3xl bg-[#F7F4EE] border border-zinc-200 p-6 sm:p-10 grid lg:grid-cols-12 gap-8 items-center animate-fade-up"
        >
          <div className="lg:col-span-6 space-y-5">
            <h3 className="font-editorial text-3xl sm:text-4xl tracking-tight leading-[1.1] text-zinc-950 font-normal">
              {persona.headline}
            </h3>
            <p className="text-sm sm:text-base text-zinc-600 leading-relaxed">
              {persona.description}
            </p>
            <ul className="space-y-2.5 pt-1">
              {persona.bullets.map((bullet) => (
                <li
                  key={bullet}
                  className="flex items-start gap-2.5 text-sm text-zinc-800 font-medium"
                >
                  <span className="w-5 h-5 rounded-full bg-emerald-100 text-emerald-700 flex items-center justify-center shrink-0 mt-0.5">
                    <Check className="w-3 h-3" />
                  </span>
                  {bullet}
                </li>
              ))}
            </ul>
          </div>

          <div className="lg:col-span-6">
            <div className="rounded-2xl bg-white border border-zinc-200 shadow-sm overflow-hidden">
              <div className="px-5 py-3.5 border-b border-zinc-100 flex items-center justify-between gap-2 bg-[#FAF9F6]">
                <span className="text-xs font-bold text-zinc-900">
                  {persona.previewTitle}
                </span>
                <span className="text-[11px] font-semibold px-2.5 py-0.5 rounded-full bg-emerald-50 text-emerald-700 border border-emerald-200">
                  {persona.previewMetric}
                </span>
              </div>
              <div className="divide-y divide-zinc-100">
                {persona.previewRows.map((row) => (
                  <div
                    key={row.name}
                    className="px-5 py-3.5 flex items-center justify-between gap-3 text-xs"
                  >
                    <span className="font-medium text-zinc-800 truncate">
                      {row.name}
                    </span>
                    <div className="flex items-center gap-2.5 shrink-0">
                      <span className="font-mono text-[10px] px-2 py-0.5 rounded-md bg-[#F7F4EE] border border-zinc-200 text-zinc-700 font-semibold">
                        {row.tag}
                      </span>
                      <span className="text-[11px] text-zinc-400 w-14 text-right">
                        {row.time}
                      </span>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          </div>
        </div>

        {/* Niche Pill Directory */}
        <div className="mt-12 text-center">
          <p className="text-xs font-semibold uppercase tracking-[0.12em] text-zinc-500 mb-4">
            Tailored playbooks across 18 creator &amp; studio niches
          </p>
          <div className="flex flex-wrap justify-center gap-2">
            {NICHES.map((niche) => {
              const isSelected = selectedNiche === niche
              return (
                <button
                  key={niche}
                  type="button"
                  onClick={() => setSelectedNiche(niche)}
                  className={`px-3.5 py-1.5 rounded-full text-xs font-medium border transition-colors ${
                    isSelected
                      ? 'bg-zinc-900 text-[#F7F4EE] border-zinc-900'
                      : 'bg-[#FAF9F6] text-zinc-700 border-zinc-200 hover:border-zinc-400'
                  }`}
                >
                  {niche}
                </button>
              )
            })}
          </div>
          <p className="mt-3 text-xs text-zinc-500">
            Selected niche:{' '}
            <strong className="text-emerald-700">{selectedNiche}</strong> — ready
            with pre-written comment &amp; DM copy.
          </p>
        </div>
      </Container>
    </section>
  )
}
