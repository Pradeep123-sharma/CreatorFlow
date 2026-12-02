import { Check, X } from 'lucide-react'
import { COMPARISON_POINTS } from '../../data/landingData'
import { Container } from '../ui/Container'
import { SectionHeading } from '../ui/SectionHeading'

export function ComparisonSection() {
  return (
    <section className="py-16 sm:py-24 bg-white border-y border-zinc-200">
      <Container>
        <SectionHeading
          eyebrow="Calm vs. Chaos"
          title="Stop replying to comments"
          highlight="by hand at midnight"
          description="Keep your personal tone without sacrificing your evenings—or losing high-intent followers to a buried bio link."
        />

        <div className="mt-12 grid md:grid-cols-2 gap-6 max-w-5xl mx-auto">
          {/* Manual Way */}
          <div className="rounded-3xl bg-[#FAF9F6] border border-zinc-200 p-7 sm:p-8">
            <div className="flex items-center justify-between pb-4 border-b border-zinc-200">
              <h3 className="font-bold text-lg text-zinc-900">
                Replying manually
              </h3>
              <span className="text-xs font-medium text-zinc-500">
                The old bottleneck
              </span>
            </div>
            <ul className="mt-6 space-y-4">
              {COMPARISON_POINTS.manual.map((point) => (
                <li
                  key={point}
                  className="flex items-start gap-3 text-sm text-zinc-600 leading-relaxed"
                >
                  <span className="w-5 h-5 rounded-full bg-rose-100 text-rose-700 flex items-center justify-center shrink-0 mt-0.5">
                    <X className="w-3 h-3" />
                  </span>
                  {point}
                </li>
              ))}
            </ul>
          </div>

          {/* Influexa Way */}
          <div className="rounded-3xl bg-zinc-900 text-[#F7F4EE] p-7 sm:p-8 shadow-md">
            <div className="flex items-center justify-between pb-4 border-b border-zinc-800">
              <h3 className="font-bold text-lg text-white">With Influexa</h3>
              <span className="text-[11px] font-semibold px-2.5 py-0.5 rounded-full bg-emerald-500/20 text-emerald-300">
                Editorial Studio
              </span>
            </div>
            <ul className="mt-6 space-y-4">
              {COMPARISON_POINTS.influexa.map((point) => (
                <li
                  key={point}
                  className="flex items-start gap-3 text-sm text-zinc-200 leading-relaxed"
                >
                  <span className="w-5 h-5 rounded-full bg-emerald-500/20 text-emerald-300 flex items-center justify-center shrink-0 mt-0.5">
                    <Check className="w-3 h-3" />
                  </span>
                  {point}
                </li>
              ))}
            </ul>
          </div>
        </div>
      </Container>
    </section>
  )
}
