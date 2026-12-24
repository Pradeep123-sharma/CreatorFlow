import { describe, expect, it } from 'vitest'
import { getUserDisplayName } from './userDisplayName'

describe('user dashboard display name', () => {
  it('prefers the trimmed profile name over the email address', () => {
    expect(getUserDisplayName({ fullName: '  Alex Creator  ', email: 'alex@example.com' }))
      .toBe('Alex Creator')
  })

  it('falls back to the email or provided label when no name is set', () => {
    expect(getUserDisplayName({ email: 'alex@example.com' }, 'Creator account'))
      .toBe('alex@example.com')
    expect(getUserDisplayName({}, 'Creator account')).toBe('Creator account')
  })
})
