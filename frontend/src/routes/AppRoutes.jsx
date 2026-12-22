import { useEffect, useState } from 'react'
import { AuthPage } from '../pages/AuthPage'
import { ConnectInstagramPage } from '../pages/ConnectInstagramPage'
import { DashboardPage } from '../pages/DashboardPage'
import { LandingPage } from '../pages/LandingPage'
import { NotFoundPage, UnauthorizedPage } from '../pages/StatusPages'
import { resolveDashboardScreen } from './dashboardRoutes'
import { ProtectedRoute } from './ProtectedRoute'
import {
  ForgotPasswordPage,
  ResetPasswordPage,
  VerifyEmailPage,
} from '../pages/PasswordRecoveryPages'
import {
  DataRemovalPage,
  PrivacyPolicyPage,
  TermsOfServicePage,
} from '../pages/LegalPages'
import { AdminRoute } from '../admin/components/AdminRoute'
import { AdminLayout } from '../admin/components/AdminLayout'
import { AdminOverview } from '../admin/pages/AdminOverview'
import { AdminUsers } from '../admin/pages/AdminUsers'
import { AdminInstagramAccounts } from '../admin/pages/AdminInstagramAccounts'
import { AdminDeliveries } from '../admin/pages/AdminDeliveries'
import { AdminWebhooks } from '../admin/pages/AdminWebhooks'
import { AdminCompliance } from '../admin/pages/AdminCompliance'
import { AdminAuditLogs } from '../admin/pages/AdminAuditLogs'
import { InstagramOAuthCallback } from '../pages/InstagramOAuthCallback'
import { AdminPlans } from '../admin/pages/AdminPlans'
import { AdminPayments } from '../admin/pages/AdminPayments'
import { AccountSettingsScreen } from '../pages/dashboard/AccountSettingsScreen'

export function AppRoutes() {
  const [pathname, setPathname] = useState(window.location.pathname)

  useEffect(() => {
    const handlePopState = () => setPathname(window.location.pathname)
    window.addEventListener('popstate', handlePopState)
    return () => window.removeEventListener('popstate', handlePopState)
  }, [])

  const path = pathname.replace(/\/+$/, '') || '/'
  const dashboardScreen = resolveDashboardScreen(path)
  const redirectTo = new URLSearchParams(window.location.search).get('redirectTo')
    || '/dashboard'

  if (path === '/') return <LandingPage />
  if (path === '/login') return <AuthPage mode="login" redirectTo={redirectTo} />
  if (path === '/admin/login') return <AuthPage mode="login" redirectTo="/admin" />
  if (path === '/register') return <AuthPage mode="register" redirectTo={redirectTo} />
  if (path === '/forgot-password') return <ForgotPasswordPage />
  if (path === '/reset-password') return <ResetPasswordPage />
  if (path === '/verify-email') return <VerifyEmailPage />
  if (path === '/unauthorized') return <UnauthorizedPage />
  if (path === '/privacy') return <PrivacyPolicyPage />
  if (path === '/terms') return <TermsOfServicePage />
  if (path === '/data-removal') return <DataRemovalPage />
  if (path.startsWith('/admin')) {
    if (path === '/admin') {
      return (
        <AdminRoute>
          <AdminLayout><AdminOverview /></AdminLayout>
        </AdminRoute>
      )
    }
    const adminPages = {
      '/admin/users': AdminUsers,
      '/admin/instagram-accounts': AdminInstagramAccounts,
      '/admin/deliveries': AdminDeliveries,
      '/admin/webhooks': AdminWebhooks,
      '/admin/compliance': AdminCompliance,
      '/admin/audit-logs': AdminAuditLogs,
      '/admin/plans': AdminPlans,
      '/admin/payments': AdminPayments,
      '/admin/settings': AccountSettingsScreen,
    }
    const AdminPage = adminPages[path]
    if (AdminPage) {
      return (
        <AdminRoute>
          <AdminLayout><AdminPage /></AdminLayout>
        </AdminRoute>
      )
    }
  }
  if (path === '/instagram') {
    const isOAuthCallback = new URLSearchParams(window.location.search).has(
      'oauth',
    )

    return isOAuthCallback ? (
      <ProtectedRoute><InstagramOAuthCallback /></ProtectedRoute>
    ) : (
      <ProtectedRoute>
        <ConnectInstagramPage />
      </ProtectedRoute>
    )
  }
  if (dashboardScreen) {
    return (
      <ProtectedRoute>
        <DashboardPage initialScreen={dashboardScreen} />
      </ProtectedRoute>
    )
  }
  if (path === '/connect-instagram') {
    return (
      <ProtectedRoute>
        <ConnectInstagramPage />
      </ProtectedRoute>
    )
  }

  return <NotFoundPage />
}
