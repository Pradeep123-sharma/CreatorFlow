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

export function AppRoutes() {
  const [pathname, setPathname] = useState(window.location.pathname)

  useEffect(() => {
    const handlePopState = () => setPathname(window.location.pathname)
    window.addEventListener('popstate', handlePopState)
    return () => window.removeEventListener('popstate', handlePopState)
  }, [])

  const path = pathname.replace(/\/+$/, '') || '/'
  const dashboardScreen = resolveDashboardScreen(path)

  if (path === '/') return <LandingPage />
  if (path === '/login') return <AuthPage mode="login" />
  if (path === '/register') return <AuthPage mode="register" />
  if (path === '/forgot-password') return <ForgotPasswordPage />
  if (path === '/reset-password') return <ResetPasswordPage />
  if (path === '/verify-email') return <VerifyEmailPage />
  if (path === '/unauthorized') return <UnauthorizedPage />
  if (path === '/privacy') return <PrivacyPolicyPage />
  if (path === '/terms') return <TermsOfServicePage />
  if (path === '/data-removal') return <DataRemovalPage />
  if (path === '/instagram') {
    const isOAuthCallback = new URLSearchParams(window.location.search).has(
      'oauth',
    )

    return isOAuthCallback ? (
      <ProtectedRoute>
        <DashboardPage initialScreen="overview" />
      </ProtectedRoute>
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
