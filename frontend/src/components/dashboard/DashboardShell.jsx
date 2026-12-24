import { useState } from 'react'
import {
  ChevronDown,
  LogOut,
  Menu,
  PanelLeftClose,
  PanelLeftOpen,
  X,
} from 'lucide-react'
import { BrandLogo } from '../ui/BrandLogo'
import { getUserDisplayName } from './userDisplayName'

function Navigation({ items, activeItem, onNavigate, collapsed }) {
  return (
    <nav aria-label="Dashboard sections" className="space-y-1">
      {items.map(({ id, label, icon: Icon }) => {
        const active = activeItem === id
        return (
          <button
            type="button"
            key={id}
            onClick={() => onNavigate(id)}
            aria-current={active ? 'page' : undefined}
            title={collapsed ? label : undefined}
            className={`group flex w-full items-center gap-3 rounded-xl px-3 py-2.5 text-left text-sm font-medium transition ${
              active
                ? 'bg-zinc-900 text-white shadow-sm'
                : 'text-zinc-600 hover:bg-zinc-100 hover:text-zinc-950'
            }`}
          >
            <Icon
              className={`h-4 w-4 shrink-0 ${
                active ? 'text-emerald-300' : 'text-zinc-400 group-hover:text-zinc-700'
              }`}
            />
            {!collapsed && <span>{label}</span>}
          </button>
        )
      })}
    </nav>
  )
}

function WorkspaceSidebar({
  items,
  activeItem,
  onNavigate,
  sidebarAction,
  sidebarDetails,
  workspaceSwitch,
  onSignOut,
  isSigningOut,
  onCloseMenu,
  collapsed = false,
  mobile = false,
  onClose,
}) {
  return (
    <aside
      className="clay-sidebar flex h-full min-h-0 flex-col overflow-hidden rounded-2xl border border-zinc-200/80 bg-[#FAF9F6] p-3 shadow-sm transition-[width] duration-200"
    >
      <div
        className={`mb-5 flex min-h-9 items-center ${
          collapsed ? 'justify-center' : 'justify-between px-1'
        }`}
      >
        {collapsed ? (
          <span
            aria-label="Influexa"
            className="flex h-8 w-8 items-center justify-center rounded-full bg-zinc-900 text-xs font-bold text-[#F7F4EE]"
          >
            in
          </span>
        ) : (
          <BrandLogo />
        )}
        {mobile && (
          <button
            type="button"
            onClick={onClose}
            aria-label="Close dashboard menu"
            className="rounded-full border border-zinc-300 bg-white p-2 text-zinc-600 transition hover:bg-zinc-50 hover:text-zinc-950 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-700"
          >
            <X className="h-4 w-4" />
          </button>
        )}
      </div>

      {typeof sidebarAction === 'function' ? sidebarAction(collapsed) : sidebarAction}
      <div className="min-h-0 flex-1 overflow-y-auto overscroll-contain py-1 [scrollbar-gutter:stable]">
        <Navigation
          items={items}
          activeItem={activeItem}
          onNavigate={onNavigate}
          collapsed={collapsed}
        />
      </div>

      <div className="mt-auto pt-5">
        {typeof sidebarDetails === 'function' ? sidebarDetails(collapsed) : sidebarDetails}
        {workspaceSwitch && (
          <a
            href={workspaceSwitch.href}
            onClick={(event) => {
              if (!workspaceSwitch.onClick) return
              event.preventDefault()
              workspaceSwitch.onClick()
              onCloseMenu()
            }}
            title={collapsed ? workspaceSwitch.label : undefined}
            className={`mb-1 flex w-full items-center gap-3 rounded-xl px-3 py-2.5 text-left text-sm font-semibold text-emerald-800 transition hover:bg-emerald-50 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-700 ${
              collapsed ? 'justify-center px-2' : ''
            }`}
          >
            {workspaceSwitch.icon}
            {!collapsed && <span>{workspaceSwitch.label}</span>}
          </a>
        )}
        <button
          type="button"
          onClick={onSignOut}
          disabled={isSigningOut}
          title={collapsed ? 'Log out' : undefined}
          className={`flex w-full items-center gap-3 rounded-xl px-3 py-2.5 text-left text-sm font-medium text-zinc-600 transition hover:bg-red-50 hover:text-red-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-red-700 disabled:cursor-wait disabled:opacity-60 ${
            collapsed ? 'justify-center px-2' : ''
          }`}
        >
          <LogOut className="h-4 w-4 shrink-0" />
          {!collapsed && <span>{isSigningOut ? 'Signing out…' : 'Log out'}</span>}
        </button>
      </div>
    </aside>
  )
}

export function DashboardShell({
  children,
  user,
  items,
  activeItem,
  onNavigate,
  workspaceLabel = 'My Workspace',
  sidebarAction,
  sidebarDetails,
  workspaceSwitch,
  onSignOut,
  isSigningOut,
  headerAction,
  footer,
  mobileMenuOpen,
  onMobileMenuOpenChange,
}) {
  const [localMobileMenuOpen, setLocalMobileMenuOpen] = useState(false)
  const [isSidebarCollapsed, setIsSidebarCollapsed] = useState(false)
  const isMobileMenuOpen = mobileMenuOpen ?? localMobileMenuOpen
  const setIsMobileMenuOpen = onMobileMenuOpenChange ?? setLocalMobileMenuOpen
  const currentLabel = items.find((item) => item.id === activeItem)?.label || workspaceLabel

  const navigate = (id) => {
    onNavigate(id)
    setIsMobileMenuOpen(false)
  }

  const sidebarProps = {
    items,
    activeItem,
    onNavigate: navigate,
    sidebarAction,
    sidebarDetails,
    workspaceSwitch,
    onSignOut,
    isSigningOut,
    onCloseMenu: () => setIsMobileMenuOpen(false),
  }

  return (
    <main className="clay-dashboard h-screen overflow-hidden px-4 text-zinc-900 sm:px-6">
      <div className="mx-auto flex h-full w-full max-w-[1440px] flex-col">
        <header className="flex shrink-0 items-center justify-between border-b border-zinc-200/80 py-4">
          <div className="flex min-w-0 items-center gap-3">
            <button
              type="button"
              onClick={() => setIsSidebarCollapsed((collapsed) => !collapsed)}
              aria-label={isSidebarCollapsed ? 'Expand sidebar' : 'Collapse sidebar'}
              aria-pressed={isSidebarCollapsed}
              title={isSidebarCollapsed ? 'Expand sidebar' : 'Collapse sidebar'}
              className="hidden rounded-full border border-zinc-300 bg-white/70 p-2.5 text-zinc-600 transition hover:bg-white hover:text-zinc-950 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-700 lg:inline-flex"
            >
              {isSidebarCollapsed ? (
                <PanelLeftOpen className="h-4 w-4" />
              ) : (
                <PanelLeftClose className="h-4 w-4" />
              )}
            </button>
            <div className="lg:hidden">
              <BrandLogo />
            </div>
            <p className="hidden truncate text-sm font-semibold text-zinc-700 lg:block">
              {currentLabel}
            </p>
          </div>
          <div className="flex items-center gap-2">
            {headerAction}
            <button
              type="button"
              onClick={() => setIsMobileMenuOpen((open) => !open)}
              aria-expanded={isMobileMenuOpen}
              aria-label={isMobileMenuOpen ? 'Close dashboard menu' : 'Open dashboard menu'}
              className="rounded-full border border-zinc-300 bg-white/70 p-2.5 text-zinc-600 transition hover:bg-white hover:text-zinc-950 lg:hidden"
            >
              {isMobileMenuOpen ? <X className="h-4 w-4" /> : <Menu className="h-4 w-4" />}
            </button>
            <div className="flex items-center gap-2 rounded-full border border-zinc-200 bg-white/70 py-1.5 pl-1.5 pr-2 sm:pr-3">
              <span className="flex h-7 w-7 items-center justify-center rounded-full bg-emerald-100 text-xs font-bold uppercase text-emerald-800">
                {getUserDisplayName(user, 'Creator account')[0] || 'C'}
              </span>
              <span className="hidden max-w-48 sm:block">
                <span className="block text-[10px] font-medium leading-4 text-zinc-500">
                  {workspaceLabel}
                </span>
                <span className="block truncate text-xs font-semibold leading-4 text-zinc-700">
                  {getUserDisplayName(user, 'Creator account')}
                </span>
              </span>
              <ChevronDown className="hidden h-3.5 w-3.5 text-zinc-400 sm:block" />
            </div>
          </div>
        </header>

        {isMobileMenuOpen && (
          <div
            className="fixed inset-0 z-50 bg-zinc-950/30 p-3 lg:hidden"
            onClick={() => setIsMobileMenuOpen(false)}
          >
            <div className="h-full w-full max-w-sm" onClick={(event) => event.stopPropagation()}>
              <WorkspaceSidebar
                {...sidebarProps}
                onClose={() => setIsMobileMenuOpen(false)}
                mobile
              />
            </div>
          </div>
        )}

        <div
          className={`grid min-h-0 flex-1 gap-4 py-3 lg:gap-6 ${
            isSidebarCollapsed
              ? 'lg:grid-cols-[76px_minmax(0,1fr)]'
              : 'lg:grid-cols-[260px_minmax(0,1fr)]'
          }`}
        >
          <div className="hidden h-full min-h-0 lg:block">
            <WorkspaceSidebar {...sidebarProps} collapsed={isSidebarCollapsed} />
          </div>
          <section className="min-h-0 min-w-0 overflow-y-auto overscroll-contain px-1 py-3">
            {children}
            {footer}
          </section>
        </div>
      </div>
    </main>
  )
}
