
import { useState } from 'react'
import { InstagramPhonePreview } from '../InstagramPhonePreview'
import { HERO_SCENARIOS } from '../../data/landingData'

export function HeroPhonePreview() {
  const [activeId, setActiveId] = useState(HERO_SCENARIOS[0].id)
  const [ctaTapped, setCtaTapped] = useState(false)

  const active =
    HERO_SCENARIOS.find((item) => item.id === activeId) ||
    HERO_SCENARIOS[0]

  const handleSelectScenario = (id) => {
    setActiveId(id)
    setCtaTapped(false)
  }

  return (
    <div className="
      clay-phone-studio
      mx-auto flex w-full max-w-[380px]
      flex-col gap-3
      rounded-[32px]
      border border-white/60
      bg-[#DFB2F2]
      p-3 sm:p-4
      shadow-[0_20px_40px_rgba(15,15,18,0.18),inset_5px_5px_12px_rgba(255,255,255,0.65),inset_-5px_-6px_12px_rgba(15,15,18,0.10)]
    ">

      {/* PREVIEW HEADER + SCENARIO SELECTOR */}
      <div className="
        flex min-w-0
        items-center justify-between
        gap-2
      ">

        <span className="
          shrink-0
          font-mono
          text-[9px]
          font-bold
          uppercase
          leading-tight
          tracking-wider
          text-zinc-950
        ">
          Live
          <br />
          Preview
        </span>

        <div
          role="tablist"
          aria-label="Preview automated DM scenarios"
          className="
            flex min-w-0
            items-center
            gap-1
            overflow-x-auto
            rounded-full
            border border-white/60
            bg-[#EDD0FA]
            p-1
            shadow-[inset_2px_2px_5px_rgba(15,15,18,0.06),inset_-2px_-2px_5px_rgba(255,255,255,0.6)]
            [scrollbar-width:none]
            [&::-webkit-scrollbar]:hidden
          "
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
                className={`
                  shrink-0
                  rounded-full
                  px-3 py-1.5
                  font-mono
                  text-[9px]
                  font-bold
                  tracking-wide
                  transition-all duration-200
                  ${isSelected
                    ? 'bg-[#D4FF3F] text-zinc-950 shadow-[0_4px_8px_rgba(15,15,18,0.12),inset_2px_2px_4px_rgba(255,255,255,0.6)]'
                    : 'text-zinc-800 hover:bg-white/50'
                  }
                `}
              >
                {item.keyword}
              </button>
            )
          })}
        </div>
      </div>

      {/* PHONE PREVIEW */}
      <div className="clay-phone-preview w-full min-w-0">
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

    </div>
  )
}