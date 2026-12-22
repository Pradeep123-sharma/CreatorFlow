import { describe, expect, it } from 'vitest'
import { getDashboardPath, resolveDashboardScreen } from './dashboardRoutes'

describe('predefined templates dashboard route', () => {
  it('resolves its URL to the predefined templates screen', () => {
    expect(resolveDashboardScreen('/dashboard/predefined-templates')).toBe(
      'predefined-templates',
    )
  })

  it('builds the URL for the predefined templates screen', () => {
    expect(getDashboardPath('predefined-templates')).toBe(
      '/dashboard/predefined-templates',
    )
  })
})
