import { useState } from 'react'
import { Check } from 'lucide-react'
import { PRICING_PLANS } from '../../data/landingData'
import { Button } from '../ui/Button'
import { Container } from '../ui/Container'
import { SectionHeading } from '../ui/SectionHeading'

export function PricingSection({ onOpenAuth }) {
  const [annual, setAnnual] = useState(true)

  return (
    <section id="pricing" className="py-16 sm:py-24">
      <Container>
        <SectionHeading
          eyebrow="Transparent Pricing"
          title="Calm plans without"
          highlight="per-contact taxes"
          description="Start free with unlimited automations. Upgrade only when your inbox volume or team workspaces expand."
        />

        {/* Billing Cycle Toggle */}
        <div className="mt-8 flex justify-center">
          <div className="inline-flex items-center gap-1 p-1 rounded-full bg-white border border-zinc-200 shadow-xs">
            <button
              type="button"
              onClick={() => setAnnual(false)}
              className={`px-4 py-1.5 rounded-full text-xs font-semibold transition-colors ${
                !annual
                  ? 'bg-zinc-900 text-[#F7F4EE]'
                  : 'text-zinc-600 hover:text-zinc-950'
              }`}
            >
              Monthly
            </button>
            <button
              type="button"
              onClick={() => setAnnual(true)}
              className={`px-4 py-1.5 rounded-full text-xs font-semibold transition-colors inline-flex items-center gap-1.5 ${
                annual
                  ? 'bg-zinc-900 text-[#F7F4EE]'
                  : 'text-zinc-600 hover:text-zinc-950'
              }`}
            >
              Annual
              <span className="text-[10px] px-2 py-0.5 rounded-full bg-emerald-600 text-white">
                Save 20%
              </span>
            </button>
          </div>
        </div>

        {/* Plan Cards */}
        <div className="mt-10 grid lg:grid-cols-3 gap-6">
          {PRICING_PLANS.map((plan) => {
            const price = annual ? plan.annualPrice : plan.monthlyPrice
            const isDark = plan.featured

            return (
              <div
                key={plan.id}
                className={`rounded-3xl p-8 flex flex-col justify-between transition-all ${
                  isDark
                    ? 'bg-zinc-900 text-[#F7F4EE] shadow-xl border border-zinc-900'
                    : 'bg-white text-zinc-900 border border-zinc-200 shadow-xs'
                }`}
              >
                <div>
                  <div className="flex items-center justify-between gap-2">
                    <h3 className="font-bold text-lg">{plan.name}</h3>
                    {plan.badge && (
                      <span className="text-[11px] font-semibold px-2.5 py-0.5 rounded-full bg-emerald-500/20 text-emerald-300">
                        {plan.badge}
                      </span>
                    )}
                  </div>

                  <p
                    className={`text-xs mt-2 leading-relaxed ${
                      isDark ? 'text-zinc-400' : 'text-zinc-600'
                    }`}
                  >
                    {plan.tagline}
                  </p>

                  <div className="mt-6 flex items-baseline gap-1.5">
                    <span className="font-editorial text-5xl tracking-tight">
                      ${price}
                    </span>
                    <span
                      className={`text-xs ${
                        isDark ? 'text-zinc-400' : 'text-zinc-500'
                      }`}
                    >
                      / month {annual && price > 0 ? '(billed yearly)' : ''}
                    </span>
                  </div>

                  <ul className="mt-7 space-y-3">
                    {plan.features.map((feat) => (
                      <li
                        key={feat}
                        className={`flex items-start gap-2.5 text-sm ${
                          isDark ? 'text-zinc-200' : 'text-zinc-700'
                        }`}
                      >
                        <Check
                          className={`w-4 h-4 shrink-0 mt-0.5 ${
                            isDark ? 'text-emerald-400' : 'text-emerald-700'
                          }`}
                        />
                        {feat}
                      </li>
                    ))}
                  </ul>
                </div>

                <Button
                  variant={isDark ? 'light' : 'secondary'}
                  size="lg"
                  className="mt-8 w-full"
                  onClick={() => onOpenAuth('signup', plan.name)}
                >
                  {plan.cta}
                </Button>
              </div>
            )
          })}
        </div>
      </Container>
    </section>
  )
}
