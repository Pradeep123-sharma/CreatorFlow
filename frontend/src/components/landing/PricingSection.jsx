import { useEffect, useState } from 'react'
import { Check } from 'lucide-react'
import { getPublishedPlans } from '../../services/planService'
import { formatPlanBillingTerm, getPlanForOption, planMatchesBillingOption, planOptions } from '../../data/planCatalog'
import { Button } from '../ui/Button'
import { Container } from '../ui/Container'
import { SectionHeading } from '../ui/SectionHeading'

const features = [
  '1 Instagram account',
  'Unlimited DMs, subject to Meta API policies and restrictions',
  'No watermark',
  'Comment-to-DM automation',
  'Story reply automation',
  'Follow-check automation ("Follow to get link")',
]

function formatPrice(priceMinor, currency) {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: currency || 'INR',
    maximumFractionDigits: 2,
  }).format(Number(priceMinor || 0) / 100)
}

export function PricingSection({ onOpenAuth }) {
  const [selectedId, setSelectedId] = useState('yearly')
  const [plans, setPlans] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    let active = true
    getPublishedPlans()
      .then((result) => {
        if (active) setPlans(result)
      })
      .catch((requestError) => {
        if (active) setError(requestError.message)
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => { active = false }
  }, [])

  const selectedOption = planOptions.find((option) => option.id === selectedId) || planOptions[2]
  const selectedPlan = getPlanForOption(plans, selectedOption)
  const monthlyPlan = getPlanForOption(plans, planOptions[0])
  const billingTermMatches = selectedPlan && planMatchesBillingOption(selectedPlan, selectedOption)
  const displayPriceMinor = selectedPlan?.priceMinor
  const displayCurrency = selectedPlan?.currency || 'INR'
  const monthlyEquivalent = billingTermMatches && selectedOption.months > 1
    ? Math.round(Number(displayPriceMinor) / selectedOption.months)
    : null
  const totalPrice = selectedPlan ? formatPrice(displayPriceMinor, displayCurrency) : null
  const durationLabel = selectedPlan ? formatPlanBillingTerm(selectedPlan) : null
  const computedSavings = billingTermMatches && monthlyPlan
    && planMatchesBillingOption(monthlyPlan, planOptions[0])
    && selectedOption.months > 1
    ? Math.round((1 - (
      Number(selectedPlan.priceMinor) / selectedOption.months
    ) / Number(monthlyPlan.priceMinor)) * 100)
    : null

  return (
    <section id="pricing" className="clay-pricing py-16 sm:py-24">
      <Container>
        <SectionHeading
          eyebrow="Plans & Pricing"
          title="A clear plan for"
          highlight="your creator workflow"
          description="Published options and feature details are shown up front, with no surprise charges."
        />

        <div className="clay-card mx-auto mt-10 max-w-xl rounded-[32px] border border-black/10 bg-white p-5 sm:p-7">
          <div className="flex items-start justify-between gap-3">
            <div>
              <h3 className="text-base font-bold text-zinc-950">Creator Plan</h3>
              <p className="mt-1 text-xs leading-5 text-zinc-600">
                Solo-account Instagram DM automation billed by your chosen term.
              </p>
            </div>
            {computedSavings > 0 && (
              <span className="shrink-0 rounded-full bg-emerald-100 px-2.5 py-1 text-[10px] font-bold text-emerald-800">
                Save ~{computedSavings}%
              </span>
            )}
          </div>

          <div className="mt-5 grid grid-cols-3 gap-1 rounded-xl border border-zinc-200 bg-zinc-50 p-1">
            {planOptions.map((option) => {
              const isSelected = selectedId === option.id
              const plan = getPlanForOption(plans, option)
              return (
                <button
                  type="button"
                  key={option.id}
                  onClick={() => setSelectedId(option.id)}
                  aria-pressed={isSelected}
                  className={`min-h-12 rounded-lg px-2 py-1.5 text-center text-xs font-semibold transition ${
                    isSelected
                      ? 'bg-zinc-900 text-white shadow-sm'
                      : 'text-zinc-700 hover:bg-white'
                  }`}
                >
                  <span className="block">{option.label}</span>
                  {option.months > 1 && (
                    <span className={`mt-0.5 block text-[9px] ${isSelected ? 'text-emerald-300' : 'text-emerald-700'}`}>
                      {plan && monthlyPlan && planMatchesBillingOption(plan, option) && planMatchesBillingOption(monthlyPlan, planOptions[0])
                        ? `Save ~${Math.round((1 - (Number(plan.priceMinor) / option.months) / Number(monthlyPlan.priceMinor)) * 100)}%`
                        : ''}
                    </span>
                  )}
                </button>
              )
            })}
          </div>

          <div className="mt-5">
            {loading ? (
              <p className="text-sm text-zinc-500" role="status">Loading published plans…</p>
            ) : error ? (
              <p className="text-sm text-red-700" role="alert">{error}</p>
            ) : (
              <>
                <p className="font-editorial text-3xl leading-tight text-zinc-950 sm:text-4xl">
                  {!selectedPlan
                    ? 'Unavailable'
                    : billingTermMatches && selectedOption.months > 1
                      ? `~${formatPrice(monthlyEquivalent, displayCurrency)}/month`
                      : billingTermMatches
                        ? `${totalPrice}/month`
                        : `${totalPrice} for ${durationLabel}`}
                </p>
                {selectedPlan && (
                  <p className="mt-1 text-xs text-zinc-600">
                    Total payable: <span className="font-semibold text-zinc-900">{totalPrice}</span> for {durationLabel}
                  </p>
                )}
                {!selectedPlan && !loading && !error && (
                  <p className="mt-2 text-xs text-amber-800" role="status">
                    No active published plan is available for this billing option.
                  </p>
                )}
                {selectedPlan && !billingTermMatches && (
                  <p role="alert" className="mt-2 text-xs leading-5 text-amber-800">
                    This plan is named {selectedOption.label}, but its backend billing term is {durationLabel}. An administrator must correct the billing term before it can be purchased as {selectedOption.label.toLowerCase()}.
                  </p>
                )}
              </>
              )}
          </div>

          <ul className="mt-5 space-y-2.5">
            {features.map((feature) => (
              <li key={feature} className="flex items-start gap-2 text-xs leading-5 text-zinc-700">
                <Check className="mt-0.5 h-3.5 w-3.5 shrink-0 text-emerald-700" />
                {feature}
              </li>
            ))}
          </ul>

          <Button
            variant="primary"
            size="lg"
            className="mt-6 w-full rounded-full bg-zinc-900 text-white hover:bg-zinc-800"
            disabled={loading || Boolean(error) || !selectedPlan || !billingTermMatches}
            onClick={() => onOpenAuth('signup', `Creator ${selectedOption.label}`)}
          >
            Choose Creator {selectedOption.label}
          </Button>
          <p className="mt-2 text-center text-[10px] text-zinc-500">
            Plan selection does not start a subscription.
          </p>
        </div>
      </Container>
    </section>
  )
}
