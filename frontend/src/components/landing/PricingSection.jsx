import { useEffect, useState } from 'react'
import { Check } from 'lucide-react'
import { getPublishedPlans } from '../../services/planService'
import {
  formatPlanBillingTerm,
  getPlanForOption,
  planMatchesBillingOption,
  planOptions,
} from '../../data/planCatalog'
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

    return () => {
      active = false
    }
  }, [])

  const selectedOption =
    planOptions.find((option) => option.id === selectedId) || planOptions[2]

  const selectedPlan = getPlanForOption(plans, selectedOption)
  const monthlyPlan = getPlanForOption(plans, planOptions[0])

  const billingTermMatches =
    selectedPlan && planMatchesBillingOption(selectedPlan, selectedOption)

  const displayPriceMinor = selectedPlan?.priceMinor
  const displayCurrency = selectedPlan?.currency || 'INR'

  const monthlyEquivalent =
    billingTermMatches && selectedOption.months > 1
      ? Math.round(Number(displayPriceMinor) / selectedOption.months)
      : null

  const totalPrice = selectedPlan
    ? formatPrice(displayPriceMinor, displayCurrency)
    : null

  const durationLabel = selectedPlan
    ? formatPlanBillingTerm(selectedPlan)
    : null

  /* const computedSavings =
    billingTermMatches &&
      monthlyPlan &&
      planMatchesBillingOption(monthlyPlan, planOptions[0]) &&
      selectedOption.months > 1
      ? Math.round(
        (1 -
          Number(selectedPlan.priceMinor) /
          selectedOption.months /
          Number(monthlyPlan.priceMinor)) *
        100
      )
      : null */

  return (
    <section
      id="pricing"
      className="clay-pricing px-4 py-16 sm:px-6 sm:py-24"
    >
      <Container>

        {/* SECTION HEADING */}
        <SectionHeading
          eyebrow="Plans & Pricing"
          title="A clear plan for"
          highlight="your creator workflow"
          description="Published options and feature details are shown up front, with no surprise charges."
        />

        {/* MAIN HORIZONTAL PRICING CARD */}
        <div
          className="
            mx-auto mt-10
            max-w-5xl
            rounded-[30px] sm:rounded-[36px]
            border border-white/40
            bg-[#D4FF3F]
            p-5 sm:p-7 lg:p-9
            shadow-[0_18px_35px_rgba(15,15,18,0.16),inset_5px_5px_12px_rgba(255,255,255,0.55),inset_-5px_-5px_14px_rgba(15,15,18,0.10)]
          "
        >
          <div
            className="
              grid grid-cols-1
              items-stretch
              gap-6
              lg:grid-cols-[1fr_1fr]
              lg:gap-7
            "
          >

            {/* LEFT COLUMN - PLAN & PRICING */}
            <div className="flex min-w-0 flex-col">

              <div>
                <h3 className="text-lg font-bold text-zinc-950">
                  Creator Plan
                </h3>

                <p className="mt-1 max-w-sm text-xs leading-5 text-zinc-800 sm:text-sm">
                  Solo-account Instagram DM automation billed by your chosen
                  term.
                </p>
              </div>
              
              {/* BILLING OPTIONS */}
              <div
                className="
                  mt-6 grid grid-cols-3 gap-1
                  rounded-2xl border border-white/50
                  bg-[#E5FF8A] p-1
                  shadow-[inset_3px_3px_8px_rgba(15,15,18,0.08),inset_-3px_-3px_8px_rgba(255,255,255,0.7)]
                "
              >
                {planOptions.map((option) => {
                  const isSelected = selectedId === option.id
                  const plan = getPlanForOption(plans, option)

                  return (
                    <button
                      type="button"
                      key={option.id}
                      onClick={() => setSelectedId(option.id)}
                      aria-pressed={isSelected}
                      className={`
                        flex min-h-12 flex-col items-center justify-center
                        rounded-xl px-1.5 py-2
                        text-center text-xs font-semibold
                        transition-all duration-300
                        ${isSelected
                          ? 'bg-[#CB83E8] text-zinc-950 shadow-[0_5px_12px_rgba(15,15,18,0.18),inset_2px_2px_5px_rgba(255,255,255,0.5)]'
                          : 'text-zinc-800 hover:bg-white/40'
                        }
                      `}
                    >
                      <span>{option.label}</span>

                      {option.months > 1 && (
                        <span className="mt-0.5 text-[10px]">
                          {plan &&
                            monthlyPlan &&
                            planMatchesBillingOption(plan, option) &&
                            planMatchesBillingOption(
                              monthlyPlan,
                              planOptions[0]
                            )
                            ? `Save ~${Math.round(
                              (1 -
                                Number(plan.priceMinor) /
                                option.months /
                                Number(monthlyPlan.priceMinor)) *
                              100
                            )}%`
                            : ''}
                        </span>
                      )}
                    </button>
                  )
                })}
              </div>

              {/* PRICE DISPLAY */}
              <div className="mt-6 min-h-[90px]">

                {loading ? (
                  <p className="text-sm text-zinc-700" role="status">
                    Loading published plans…
                  </p>
                ) : error ? (
                  <p className="text-sm text-red-700" role="alert">
                    {error}
                  </p>
                ) : (
                  <>
                    <p className="font-editorial text-3xl leading-tight text-zinc-950 sm:text-4xl">
                      {!selectedPlan
                        ? 'Unavailable'
                        : billingTermMatches && selectedOption.months > 1
                          ? `${formatPrice(
                            monthlyEquivalent,
                            displayCurrency
                          )}/month`
                          : billingTermMatches
                            ? `${totalPrice}/month`
                            : `${totalPrice} for ${durationLabel}`}
                    </p>

                    {selectedPlan && (
                      <p className="mt-2 text-xs text-zinc-800">
                        Total payable:{' '}
                        <span className="font-semibold text-zinc-950">
                          {totalPrice}
                        </span>{' '}
                        for {durationLabel}
                      </p>
                    )}

                    {!selectedPlan && (
                      <p className="mt-2 text-xs text-amber-900" role="status">
                        No active published plan is available for this billing
                        option.
                      </p>
                    )}

                    {selectedPlan && !billingTermMatches && (
                      <p
                        role="alert"
                        className="mt-2 text-xs leading-5 text-amber-900"
                      >
                        This plan is named {selectedOption.label}, but its
                        backend billing term is {durationLabel}. An
                        administrator must correct the billing term before it
                        can be purchased as {selectedOption.label.toLowerCase()}.
                      </p>
                    )}
                  </>
                )}
              </div>

              {/* CTA BUTTON */}
              <div className="mt-auto pt-4">
                <Button
                  variant="primary"
                  size="lg"
                  className="w-full rounded-full 
                    bg-[#FF7D72] text-zinc-950
                    shadow-[0_7px_14px_rgba(15,15,18,0.16),inset_3px_3px_7px_rgba(255,255,255,0.4),inset_-3px_-3px_7px_rgba(15,15,18,0.12)] 
                    hover:bg-[#F36F65]"
                  disabled={
                    loading ||
                    Boolean(error) ||
                    !selectedPlan ||
                    !billingTermMatches
                  }
                  onClick={() =>
                    onOpenAuth('signup', `Creator ${selectedOption.label}`)
                  }
                >
                  Choose Creator {selectedOption.label}
                </Button>

                <p className="mt-2 text-center text-[10px] text-zinc-800">
                  Plan selection does not start a subscription.
                </p>
              </div>
            </div>

            {/* RIGHT COLUMN - INCLUDED FEATURES */}
            <div
              className="
                flex min-w-0 flex-col
                rounded-[26px] sm:rounded-[30px]
                border border-white/50
                bg-[#EDD0FA]
                p-5 sm:p-6 lg:p-7
                shadow-[0_12px_25px_rgba(15,15,18,0.12),inset_5px_5px_12px_rgba(255,255,255,0.65),inset_-4px_-4px_10px_rgba(15,15,18,0.07)]
              "
            >
              <h4
                className="
                  font-mono text-[11px]
                  font-bold uppercase
                  tracking-[0.12em]
                  text-zinc-900
                "
              >
                Included in Creator Plan
              </h4>

              <ul className="mt-5 flex flex-1 flex-col justify-center gap-3 sm:gap-4">
                {features.map((feature) => (
                  <li
                    key={feature}
                    className="
                      flex items-start gap-3
                      text-xs leading-5
                      text-zinc-800 sm:text-sm
                    "
                  >
                    {/* Existing check color preserved */}
                    <Check
                      className="
                        mt-0.5 h-4 w-4
                        shrink-0
                        text-emerald-700
                      "
                    />

                    <span>{feature}</span>
                  </li>
                ))}
              </ul>
            </div>

          </div>
        </div>
      </Container>
    </section>
  )
}
