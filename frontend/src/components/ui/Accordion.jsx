import { useState } from 'react'
import { ChevronDown } from 'lucide-react'

export function Accordion({ items }) {
  const [openIndex, setOpenIndex] = useState(0)

  return (
    <div className="divide-y divide-zinc-200 rounded-3xl bg-white border border-zinc-200/90 shadow-sm overflow-hidden">
      {items.map((item, idx) => {
        const isOpen = openIndex === idx
        return (
          <div key={item.question} className="transition-colors">
            <button
              type="button"
              aria-expanded={isOpen}
              onClick={() => setOpenIndex(isOpen ? -1 : idx)}
              className="w-full px-6 py-5 text-left flex items-center justify-between gap-4 hover:bg-[#FAF9F6] transition-colors"
            >
              <span className="text-sm sm:text-base font-semibold text-zinc-950">
                {item.question}
              </span>
              <span
                className={`w-7 h-7 rounded-full border border-zinc-200 flex items-center justify-center shrink-0 transition-transform duration-200 ${
                  isOpen ? 'rotate-180 bg-zinc-900 text-white border-zinc-900' : 'bg-[#FAF9F6] text-zinc-600'
                }`}
              >
                <ChevronDown className="w-4 h-4" />
              </span>
            </button>
            {isOpen && (
              <div className="px-6 pb-6 pt-0 text-sm text-zinc-600 leading-relaxed animate-fade-up">
                {item.answer}
              </div>
            )}
          </div>
        )
      })}
    </div>
  )
}
