import { useEffect, useState } from 'react'
import {
  Activity,
  ArrowLeftRight,
  Camera,
  ClipboardCheck,
  LayoutDashboard,
  PackageCheck,
  ShieldCheck,
  Users,
  Webhook,
  BadgeDollarSign,
  CreditCard,
  SlidersHorizontal,
} from 'lucide-react'
import { DashboardShell } from '../../components/dashboard/DashboardShell'
import { getUserDisplayName } from '../../components/dashboard/userDisplayName'
import { ACCOUNT_PROFILE_UPDATED_EVENT } from '../../services/accountSettingsService'
import { getCurrentUser, signOut } from '../../services/authService'

const navigationItems = [
  { id: 'overview', label: 'Overview', href: '/admin', icon: LayoutDashboard },
  { id: 'users', label: 'Users', href: '/admin/users', icon: Users },
  { id: 'instagram-accounts', label: 'Instagram Accounts', href: '/admin/instagram-accounts', icon: Camera },
  { id: 'deliveries', label: 'DM Deliveries', href: '/admin/deliveries', icon: PackageCheck },
  { id: 'webhooks', label: 'Webhook Events', href: '/admin/webhooks', icon: Webhook },
  { id: 'compliance', label: 'Compliance', href: '/admin/compliance', icon: ClipboardCheck },
  { id: 'audit-logs', label: 'Audit Logs', href: '/admin/audit-logs', icon: Activity },
  { id: 'plans', label: 'Plans & Pricing', href: '/admin/plans', icon: BadgeDollarSign },
  { id: 'payments', label: 'Payments', href: '/admin/payments', icon: CreditCard },
  { id: 'settings', label: 'Account Settings', href: '/admin/settings', icon: SlidersHorizontal },
]

function getActiveItem(pathname) {
  return navigationItems.find((item) => item.href === pathname)?.id || 'overview'
}

export function AdminLayout({ children }) {
  const [user, setUser] = useState(null)
  const [isSigningOut, setIsSigningOut] = useState(false)
  const pathname = window.location.pathname.replace(/\/+$/, '') || '/admin'
  const activeItem = getActiveItem(pathname)

  useEffect(() => {
    let active = true
    getCurrentUser().then((currentUser) => {
      if (active) setUser(currentUser)
    }).catch(() => {
      if (active) setUser(null)
    })
    return () => { active = false }
  }, [])

  useEffect(() => {
    const handleProfileUpdated = (event) => {
      setUser((currentUser) => currentUser
        ? { ...currentUser, ...event.detail }
        : currentUser)
    }
    window.addEventListener(ACCOUNT_PROFILE_UPDATED_EVENT, handleProfileUpdated)
    return () => window.removeEventListener(ACCOUNT_PROFILE_UPDATED_EVENT, handleProfileUpdated)
  }, [])

  const navigate = (id) => {
    const item = navigationItems.find((navigationItem) => navigationItem.id === id)
    if (!item || item.href === window.location.pathname) return
    window.history.pushState({}, '', item.href)
    window.dispatchEvent(new PopStateEvent('popstate'))
  }

  const handleSignOut = async () => {
    setIsSigningOut(true)
    try {
      await signOut()
      window.location.assign('/login')
    } catch {
      setIsSigningOut(false)
    }
  }

  return (
    <DashboardShell
      user={user}
      items={navigationItems}
      activeItem={activeItem}
      onNavigate={navigate}
      workspaceLabel="Admin Workspace"
      sidebarDetails={(collapsed) => (
        <div className={`mb-2 rounded-xl border border-zinc-200 bg-white ${
          collapsed ? 'flex justify-center p-2' : 'p-3'
        }`}>
          {collapsed ? (
            <ShieldCheck className="h-4 w-4 text-zinc-600" />
          ) : (
            <>
              <p className="text-[11px] font-medium text-zinc-500">Admin Workspace</p>
              <p className="mt-1 truncate text-xs font-semibold text-zinc-800">
                {getUserDisplayName(user, 'Administrator')}
              </p>
            </>
          )}
        </div>
      )}
      workspaceSwitch={user?.role === 'ADMIN' ? {
        href: '/dashboard',
        label: 'Switch to User Dashboard',
        icon: <ArrowLeftRight className="h-4 w-4 shrink-0" />,
        onClick: () => {
          window.history.pushState({}, '', '/dashboard')
          window.dispatchEvent(new PopStateEvent('popstate'))
        },
      } : null}
      onSignOut={handleSignOut}
      isSigningOut={isSigningOut}
      footer={
        <footer className="mt-8 flex items-center gap-1.5 border-t border-zinc-200/80 py-4 text-xs text-zinc-500">
          <ShieldCheck className="h-3.5 w-3.5 text-emerald-700" />
          Secure administration workspace
        </footer>
      }
    >
      <div className="admin-content space-y-7">{children}</div>
    </DashboardShell>
  )
}
