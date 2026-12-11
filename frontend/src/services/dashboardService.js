import { getCurrentUser } from './authService'
import { fetchJson } from './http'
import { fetchInstagramStatus } from './instagramService'

export async function fetchDashboardData() {
  const [user, instagramStatus, summary] = await Promise.all([
    getCurrentUser(),
    fetchInstagramStatus(),
    fetchJson('/api/dashboard/summary', { cache: 'no-store' }),
  ])

  return {
    user,
    accounts: instagramStatus.accounts || [],
    summary,
  }
}
