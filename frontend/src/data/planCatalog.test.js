import { describe, expect, it } from 'vitest'
import { getPlanForOption, planMatchesBillingOption, planOptions } from './planCatalog'

describe('published plan selection', () => {
  it('uses plan identity before billing intervals when plans have the same term', () => {
    const monthly = { id: 1, code: 'CREATOR_MONTHLY', name: 'Creator Monthly', priceMinor: 19900, billingInterval: 'MONTH', billingIntervalCount: 1 }
    const quarterly = { id: 2, code: 'CREATOR_QUARTERLY', name: 'Creator Quarterly', priceMinor: 49900, billingInterval: 'MONTH', billingIntervalCount: 1 }
    const yearly = { id: 3, code: 'CREATOR_YEARLY', name: 'Creator Yearly', priceMinor: 179900, billingInterval: 'YEAR', billingIntervalCount: 1 }
    const plans = [yearly, quarterly, monthly]

    expect(getPlanForOption(plans, planOptions[0])).toBe(monthly)
    expect(getPlanForOption(plans, planOptions[1])).toBe(quarterly)
    expect(getPlanForOption(plans, planOptions[2])).toBe(yearly)
  })

  it('detects an interval that does not match the selected billing option', () => {
    const quarterlyPlan = { billingInterval: 'MONTH', billingIntervalCount: 1 }

    expect(planMatchesBillingOption(quarterlyPlan, planOptions[1])).toBe(false)
  })

  it('falls back to matching the configured duration for plans without recognizable names', () => {
    const quarterlyPlan = { id: 4, name: 'Studio', priceMinor: 49900, billingInterval: 'MONTH', billingIntervalCount: 3 }

    expect(getPlanForOption([quarterlyPlan], planOptions[1])).toBe(quarterlyPlan)
  })
})
