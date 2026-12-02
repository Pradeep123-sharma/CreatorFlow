import { BarChart3, Layers, Mail, RotateCcw } from 'lucide-react'
import {
  CAPABILITY_HIGHLIGHTS,
  COMPACT_CAPABILITIES,
} from '../../data/landingData'
import { Container } from '../ui/Container'
import { SectionHeading } from '../ui/SectionHeading'

const CAPABILITY_ICONS = {
  analytics: BarChart3,
  'email-gate': Mail,
  rewind: RotateCcw,
  workspaces: Layers,
}

export function CapabilitiesSection() {
  return (
    <section id="capabilities" className="py-16 sm:py-24">
      <Container>
        <SectionHeading
          eyebrow="Studio Capabilities"
          title="Everything you need to run"
          highlight="thoughtful DM funnels"
          description="Deep Instagram-native features wrapped in an unhurried, editorial workspace."
        />

        {/* Bento Highlights */}
        <div className="mt-12 grid md:grid-cols-2 gap-6">
          {CAPABILITY_HIGHLIGHTS.map((cap) => {
            const Icon = CAPABILITY_ICONS[cap.id] || BarChart3
            return (
              <div
                key={cap.id}
                className="rounded-3xl bg-white border border-zinc-200 p-7 flex flex-col justify-between shadow-xs"
              >
                <div>
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[11px] font-semibold uppercase tracking-[0.12em] text-emerald-700">
                      {cap.eyebrow}
                    </span>
                    <span className="w-9 h-9 rounded-2xl bg-[#F7F4EE] border border-zinc-200 flex items-center justify-center text-zinc-900">
                      <Icon className="w-4 h-4" />
                    </span>
                  </div>

                  <h3 className="font-bold text-xl text-zinc-950 mt-4">
                    {cap.title}
                  </h3>
                  <p className="text-sm text-zinc-600 mt-2 leading-relaxed">
                    {cap.description}
                  </p>
                </div>

                {cap.metrics ? (
                  <div className="mt-6 grid grid-cols-3 gap-3 rounded-2xl bg-[#F7F4EE] border border-zinc-200 p-4">
                    {cap.metrics.map((metric) => (
                      <div key={metric.label}>
                        <p className="font-editorial text-2xl sm:text-3xl text-zinc-950">
                          {metric.value}
                        </p>
                        <p className="text-[11px] text-zinc-500 font-medium">
                          {metric.label}
                        </p>
                      </div>
                    ))}
                  </div>
                ) : (
                  <div className="mt-6 pt-4 border-t border-zinc-100">
                    <span className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-emerald-50 border border-emerald-200/80 text-xs font-semibold text-emerald-800">
                      <span className="w-1.5 h-1.5 rounded-full bg-emerald-600" />
                      {cap.pill}
                    </span>
                  </div>
                )}
              </div>
            )
          })}
        </div>

        {/* Compact Capability Grid */}
        <div className="mt-6 grid sm:grid-cols-2 lg:grid-cols-4 gap-4">
          {COMPACT_CAPABILITIES.map((item) => (
            <div
              key={item.title}
              className="rounded-2xl bg-[#FAF9F6] border border-zinc-200/90 p-5"
            >
              <h4 className="font-bold text-sm text-zinc-950">{item.title}</h4>
              <p className="text-xs text-zinc-600 mt-1.5 leading-relaxed">
                {item.detail}
              </p>
            </div>
          ))}
        </div>
      </Container>
    </section>
  )
}
