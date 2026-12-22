export const planOptions = [
  { id: 'monthly', label: 'Monthly', months: 1 },
  { id: 'quarterly', label: 'Quarterly', months: 3 },
  { id: 'yearly', label: 'Yearly', months: 12 },
]

function namedPlanOption(plan) {
  const identity = `${plan.code || ''} ${plan.name || ''}`
    .toLowerCase()
    .replace(/[_-]+/g, ' ')

  if (/\b(quarter(?:ly)?|qtr)\b/.test(identity)) return 'quarterly'
  if (/\b(year(?:ly)?|annual(?:ly)?)\b/.test(identity)) return 'yearly'
  if (/\b(month(?:ly)?)\b/.test(identity)) return 'monthly'
  return null
}

function billingMonths(plan) {
  const count = Number(plan.billingIntervalCount)
  if (!Number.isFinite(count) || count < 1) return null
  if (plan.billingInterval === 'MONTH') return count
  if (plan.billingInterval === 'YEAR') return count * 12
  if (plan.billingInterval === 'QUARTER') return count * 3
  return null
}

export function planMatchesBillingOption(plan, option) {
  return billingMonths(plan) === option.months
}

export function getPlanForOption(plans, option) {
  const sortedPlans = [...plans].sort((first, second) => (
    Number(first.priceMinor) - Number(second.priceMinor)
    || Number(first.id) - Number(second.id)
  ))
  const namedPlan = sortedPlans.find((plan) => namedPlanOption(plan) === option.id)
  if (namedPlan) return namedPlan
  return sortedPlans.find((plan) => (
    namedPlanOption(plan) === null && planMatchesBillingOption(plan, option)
  )) || null
}

export function formatPlanBillingTerm(plan) {
  const interval = String(plan.billingInterval || '').toLowerCase()
  const count = Number(plan.billingIntervalCount)
  if (!interval || !Number.isFinite(count) || count < 1) return 'billing term not provided'
  return `${count} ${interval}${count === 1 ? '' : 's'}`
}
