
import { useState } from 'react'
import { ChevronDown } from 'lucide-react'

export function Accordion({ items }) {
  // Existing functionality: only one FAQ opens at a time.
  // First FAQ is open initially.
  const [openIndex, setOpenIndex] = useState(0)

  return (
    <div
      className="
        overflow-hidden
        rounded-[26px] sm:rounded-[30px]
        border border-white/50
        bg-[#EDD0FA]
        shadow-[0_16px_30px_rgba(40,20,50,0.15),inset_5px_5px_12px_rgba(255,255,255,0.65),inset_-5px_-5px_12px_rgba(100,50,120,0.08)]
      "
    >
      {items.map((item, idx) => {
        const isOpen = openIndex === idx
        const answerId = `faq-answer-${idx}`

        return (
          <div
            key={item.question}
            className={`
              ${idx !== items.length - 1
                ? 'border-b border-[#CDA8DC]/70'
                : ''}
            `}
          >
            {/* QUESTION BUTTON */}
            <button
              type="button"
              aria-expanded={isOpen}
              aria-controls={answerId}
              onClick={() =>
                setOpenIndex(isOpen ? -1 : idx)
              }
              className="
                group
                flex w-full items-center justify-between
                gap-4
                px-5 py-5
                sm:px-6 sm:py-6
                text-left
                transition-colors duration-200
                hover:bg-white/20
                focus-visible:outline-none
                focus-visible:ring-2
                focus-visible:ring-inset
                focus-visible:ring-[#A9CE20]
              "
            >
              <span
                className="
                  text-sm sm:text-base
                  font-semibold
                  leading-relaxed
                  text-[#171717]
                "
              >
                {item.question}
              </span>

              {/* LIME ARROW BUTTON */}
              <span
                className={`
                  flex h-8 w-8 shrink-0
                  items-center justify-center
                  rounded-full
                  bg-[#D4FF3F]
                  text-[#171717]
                  shadow-[0_5px_10px_rgba(15,15,18,0.14),inset_2px_2px_5px_rgba(255,255,255,0.65),inset_-2px_-2px_5px_rgba(15,15,18,0.10)]
                  transition-transform duration-300
                  ease-out
                  ${isOpen ? `rotate-180 bg-[#FF7D72]`: 'rotate-0'}
                  group-hover:scale-105
                `}
              >
                <ChevronDown className="h-4 w-4" />
              </span>
            </button>

            {/* ANIMATED ANSWER */}
            <div
              id={answerId}
              aria-hidden={!isOpen}
              className={`
                grid
                transition-[grid-template-rows,opacity]
                duration-300
                ease-in-out
                ${isOpen
                  ? 'grid-rows-[1fr] opacity-100'
                  : 'grid-rows-[0fr] opacity-0'
                }
              `}
            >
              <div className="overflow-hidden">
                <div
                  className="
                    px-5 pb-5
                    sm:px-6 sm:pb-6
                    pt-0
                    text-sm
                    leading-7
                    text-[#39313D]
                  "
                >
                  {item.answer}
                </div>
              </div>
            </div>
          </div>
        )
      })}
    </div>
  )
}
