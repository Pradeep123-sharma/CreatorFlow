import { getCurrentUser } from './authService'
import { fetchInstagramStatus } from './instagramService'

export async function fetchDashboardData() {
  const [user, instagramStatus] = await Promise.all([
    getCurrentUser(),
    fetchInstagramStatus(),
  ])

  return {
    user,
    accounts: instagramStatus.accounts || [],
  }
}
