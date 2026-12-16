import { getCurrentUser } from './authService'
import { fetchJson } from './http'
import { fetchInstagramStatus } from './instagramService'

export async function fetchDashboardData() {
  const [user, instagramStatus] = await Promise.all([
    getCurrentUser(),
    fetchInstagramStatus(),
  ])

  const uniqueAccounts = new Map()
  for (const account of instagramStatus.accounts || []) {
    const key = account.igUserId ?? account.id
    if (key !== undefined && key !== null) uniqueAccounts.set(String(key), account)
  }

  const accounts = [...uniqueAccounts.values()]
  if (accounts.length === 0) {
    return { user, accounts, summary: null }
  }

  const summary = await fetchJson('/api/dashboard/summary', { cache: 'no-store' })

  return {
    user,
    accounts,
    summary,
  }
}
