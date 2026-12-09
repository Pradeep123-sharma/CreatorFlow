const dashboardSegments = {
  overview: '',
  automations: 'automation',
  content: 'content',
  accounts: 'accounts',
  builder: 'automation-builder',
  templates: 'templates',
  activity: 'activity',
}

const screensBySegment = Object.fromEntries(
  Object.entries(dashboardSegments)
    .filter(([, segment]) => segment)
    .map(([screen, segment]) => [segment, screen]),
)

export function resolveDashboardScreen(pathname) {
  const path = pathname.replace(/\/+$/, '') || '/'
  if (path === '/dashboard') return 'overview'

  const prefix = '/dashboard/'
  if (!path.startsWith(prefix)) return null

  return screensBySegment[path.slice(prefix.length)] || null
}

export function getDashboardPath(screen) {
  const segment = dashboardSegments[screen]
  if (segment === undefined) {
    throw new Error(`Unknown dashboard screen: ${screen}`)
  }

  return segment ? `/dashboard/${segment}` : '/dashboard'
}
