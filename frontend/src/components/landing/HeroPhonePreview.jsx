import { useState } from 'react'
import { ArrowRight, CheckCheck, Sparkles } from 'lucide-react'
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
    <div className="flex flex-col items-center lg:items-end gap-4">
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

      {/* Realistic iPhone DM Frame */}
      <div className="w-full max-w-[348px] rounded-[42px] bg-zinc-950 p-3 shadow-[0_24px_60px_-15px_rgba(24,24,27,0.28)] border border-zinc-800">
        <div className="rounded-[33px] bg-white overflow-hidden">
          {/* Status Bar & Dynamic Island */}
          <div className="px-5 pt-3 pb-2 flex items-center justify-between text-[11px] font-semibold text-zinc-900 border-b border-zinc-100">
            <span>9:41</span>
            <div className="w-16 h-4 rounded-full bg-zinc-950" />
            <span>5G</span>
          </div>

          {/* Instagram DM Thread Header */}
          <div className="px-4 py-3 flex items-center justify-between border-b border-zinc-100 bg-white">
            <div className="flex items-center gap-2.5">
              <div className="w-8 h-8 rounded-full bg-emerald-100 text-emerald-800 font-bold text-xs flex items-center justify-center">
                {active.initials}
              </div>
              <div>
                <p className="text-xs font-bold text-zinc-950">
                  @{active.handle}
                </p>
                <p className="text-[10px] text-zinc-500">Active now</p>
              </div>
            </div>
            <span className="inline-flex items-center gap-1 text-[10px] font-semibold px-2.5 py-0.5 rounded-full bg-emerald-50 text-emerald-700 border border-emerald-200">
              <Sparkles className="w-2.5 h-2.5" />
              Automated
            </span>
          </div>

          {/* Thread Body */}
          <div
            key={active.id}
            className="p-4 space-y-3 bg-[#FAF9F6] min-h-[308px] flex flex-col justify-between animate-fade-up"
          >
            <div className="space-y-3">
              <div className="text-center text-[10px] text-zinc-400 font-medium">
                {active.sourceLabel}
              </div>

              {/* Follower Comment / Keyword */}
              <div className="flex justify-end">
                <div className="bg-zinc-900 text-white text-xs px-3.5 py-2 rounded-2xl rounded-br-sm max-w-[82%] shadow-xs">
                  {active.userMessage}
                </div>
              </div>

              {/* Automated Creator Reply + Card */}
              <div className="flex justify-start">
                <div className="bg-white border border-zinc-200 text-zinc-800 text-xs px-3.5 py-2.5 rounded-2xl rounded-bl-sm max-w-[88%] shadow-xs space-y-2.5">
                  <p className="leading-relaxed">{active.botReply}</p>
                  <div className="rounded-xl bg-[#F7F4EE] border border-zinc-200/90 p-2.5">
                    <p className="font-bold text-zinc-950 text-[11px]">
                      {active.cardTitle}
                    </p>
                    <p className="text-[10px] text-zinc-500 mt-0.5">
                      {active.cardMeta}
                    </p>
                    <button
                      type="button"
                      onClick={() => setCtaTapped(true)}
                      className={`mt-2 w-full py-1.5 px-2.5 rounded-lg text-[11px] font-semibold flex items-center justify-center gap-1 transition-colors ${
                        ctaTapped
                          ? 'bg-zinc-900 text-white'
                          : 'bg-emerald-700 hover:bg-emerald-800 text-white'
                      }`}
                    >
                      {ctaTapped ? (
                        <>
                          <CheckCheck className="w-3.5 h-3.5" />
                          Opened in Browser
                        </>
                      ) : (
                        <>
                          {active.ctaLabel}
                          <ArrowRight className="w-3 h-3" />
                        </>
                      )}
                    </button>
                  </div>
                </div>
              </div>

              {/* Follow-up */}
              <div className="flex justify-end">
                <div className="bg-zinc-900 text-white text-xs px-3.5 py-2 rounded-2xl rounded-br-sm">
                  {active.followUp}
                </div>
              </div>
            </div>

            {/* Footer Telemetry */}
            <div className="pt-2 border-t border-zinc-200/80 flex items-center justify-between text-[10px] font-medium text-zinc-500">
              <span>{active.stat}</span>
              <span className="text-emerald-700 font-semibold">
                Meta Official API
              </span>
            </div>
          </div>
        </div>
      </div>
    </div>
  )
}
