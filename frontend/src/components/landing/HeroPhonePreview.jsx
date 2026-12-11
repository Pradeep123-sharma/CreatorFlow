import { useState } from 'react'
import { InstagramPhonePreview } from '../InstagramPhonePreview'
import { HERO_SCENARIOS } from '../../data/landingData'

export function HeroPhonePreview() {
  const [activeId, setActiveId] = useState(HERO_SCENARIOS[0].id)
  const [ctaTapped, setCtaTapped] = useState(false)

  const active =
    HERO_SCENARIOS.find((item) => item.id === activeId) || HERO_SCENARIOS[0]

  const handleSelectScenario = (id) => {
    setActiveId(id)
    setCtaTapped(false)
  }

  return (
    <div className="flex flex-col items-center gap-4 lg:items-end">
      {/* Interactive Scenario Selector Pills */}
      <div
        role="tablist"
        aria-label="Preview automated DM scenarios"
        className="inline-flex items-center gap-1 p-1 rounded-full bg-white border border-zinc-200/90 shadow-sm max-w-full overflow-x-auto"
      >
        {HERO_SCENARIOS.map((item) => {
          const isSelected = item.id === active.id
          return (
            <button
              key={item.id}
              role="tab"
              type="button"
              aria-selected={isSelected}
              title={item.label}
              onClick={() => handleSelectScenario(item.id)}
              className={`px-3 py-1.5 rounded-full text-[11px] font-mono font-semibold whitespace-nowrap transition-all ${
                isSelected
                  ? 'bg-zinc-900 text-[#F7F4EE] shadow-xs'
                  : 'text-zinc-600 hover:text-zinc-950 hover:bg-zinc-100'
              }`}
            >
              {item.keyword}
            </button>
          )
        })}
      </div>

      <InstagramPhonePreview
        initials={active.initials}
        handle={active.handle}
        sourceLabel={active.sourceLabel}
        userMessage={active.userMessage}
        botReply={active.botReply}
        cardTitle={active.cardTitle}
        cardMeta={active.cardMeta}
        ctaLabel={active.ctaLabel}
        followUp={active.followUp}
        stat={active.stat}
        ctaTapped={ctaTapped}
        onCtaClick={() => setCtaTapped(true)}
      />
    </div>
  )
}
