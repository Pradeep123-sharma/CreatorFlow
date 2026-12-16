import { useEffect, useState } from 'react'
import {
  Activity,
  Camera, ChevronRight, LayoutDashboard, LogOut, Menu,
  ShieldCheck, Users, Webhook, X, PackageCheck,
} from 'lucide-react'
import { BrandLogo } from '../../components/ui/BrandLogo'
import { getCurrentUser, signOut } from '../../services/authService'

const navItems = [
  { label: 'Overview', href: '/admin', icon: LayoutDashboard },
  { label: 'Users', href: '/admin/users', icon: Users },
  { label: 'Instagram Accounts', href: '/admin/instagram-accounts', icon: Camera },
  { label: 'DM Deliveries', href: '/admin/deliveries', icon: PackageCheck },
  { label: 'Webhook Events', href: '/admin/webhooks', icon: Webhook },
  { label: 'Compliance', href: '/admin/compliance', icon: ShieldCheck },
  { label: 'Audit Logs', href: '/admin/audit-logs', icon: Activity },
]

function Navigation({ onNavigate }) {
  const pathname = window.location.pathname.replace(/\/+$/, '') || '/admin'
  return (
    <nav aria-label="Admin navigation" className="space-y-1">
      {navItems.map(({ label, href, icon: Icon }) => {
        const active = pathname === href
        return (
          <a key={href} href={href} onClick={onNavigate} aria-current={active ? 'page' : undefined}
            className={`flex items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-semibold transition ${active ? 'bg-zinc-900 text-white' : 'text-zinc-600 hover:bg-zinc-100 hover:text-zinc-950'}`}>
            <Icon className={`h-4 w-4 ${active ? 'text-emerald-300' : 'text-zinc-400'}`} />
            {label}
          </a>
        )
      })}
    </nav>
  )
}

export function AdminLayout({ children }) {
  const [mobileOpen, setMobileOpen] = useState(false)
  const [user, setUser] = useState(null)
  const [signingOut, setSigningOut] = useState(false)
  const pathname = window.location.pathname.replace(/\/+$/, '') || '/admin'
  const current = navItems.find((item) => item.href === pathname)

  useEffect(() => {
    getCurrentUser().then(setUser).catch(() => setUser(null))
  }, [])

  const handleSignOut = async () => {
    setSigningOut(true)
    try {
      await signOut()
      window.location.assign('/login')
    } catch {
      setSigningOut(false)
    }
  }

  const sidebar = (
    <div className="flex h-full flex-col">
      <div className="flex h-16 items-center justify-between px-5">
        <BrandLogo />
        {mobileOpen && <button type="button" aria-label="Close navigation" onClick={() => setMobileOpen(false)} className="rounded-lg p-2 text-zinc-500 lg:hidden"><X className="h-5 w-5" /></button>}
      </div>
      <div className="px-3 pt-3">
        <p className="mb-2 px-3 text-[10px] font-bold uppercase tracking-[0.16em] text-zinc-400">Admin workspace</p>
        <Navigation onNavigate={() => setMobileOpen(false)} />
      </div>
      <div className="mt-auto border-t border-zinc-200 p-3">
        <div className="mb-2 px-2 py-2">
          <p className="truncate text-sm font-semibold text-zinc-900">{user?.email || 'Administrator'}</p>
          <p className="mt-0.5 text-xs text-zinc-500">Administrator</p>
        </div>
        <button type="button" disabled={signingOut} onClick={handleSignOut} className="flex w-full items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-semibold text-zinc-600 hover:bg-red-50 hover:text-red-700">
          <LogOut className="h-4 w-4" />{signingOut ? 'Signing out…' : 'Sign out'}
        </button>
      </div>
    </div>
  )

  return (
    <div className="min-h-screen bg-zinc-50 text-zinc-900">
      <aside className="fixed inset-y-0 left-0 z-40 hidden w-64 border-r border-zinc-200 bg-white lg:block">{sidebar}</aside>
      {mobileOpen && (
        <div className="fixed inset-0 z-[70] lg:hidden">
          <button type="button" aria-label="Close menu overlay" className="absolute inset-0 bg-zinc-950/30" onClick={() => setMobileOpen(false)} />
          <aside className="absolute inset-y-0 left-0 w-[82%] max-w-72 bg-white shadow-xl">{sidebar}</aside>
        </div>
      )}
      <div className="lg:pl-64">
        <header className="sticky top-0 z-30 flex h-16 items-center justify-between border-b border-zinc-200 bg-white/95 px-4 backdrop-blur sm:px-6">
          <div className="flex items-center gap-2">
            <button type="button" aria-label="Open navigation" onClick={() => setMobileOpen(true)} className="rounded-lg border border-zinc-200 p-2 text-zinc-600 lg:hidden"><Menu className="h-4 w-4" /></button>
            <div className="hidden items-center gap-1 text-xs text-zinc-500 sm:flex"><span>Admin</span><ChevronRight className="h-3 w-3" /><span className="font-semibold text-zinc-800">{current?.label || 'Overview'}</span></div>
          </div>
          <div className="flex items-center gap-2">
            <span className="hidden rounded-full border border-emerald-200 bg-emerald-50 px-2.5 py-1 text-[11px] font-bold text-emerald-800 sm:inline">Secure session</span>
            <span className="flex h-8 w-8 items-center justify-center rounded-full bg-zinc-900 text-xs font-bold text-white">{(user?.email?.[0] || 'A').toUpperCase()}</span>
          </div>
        </header>
        <main className="mx-auto max-w-[1500px] px-4 py-6 sm:px-6 sm:py-8">{children}</main>
      </div>
    </div>
  )
}
