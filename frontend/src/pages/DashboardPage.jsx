import { useCallback, useEffect, useState } from 'react'
import {
  Activity,
  Camera,
  Check,
  ChevronDown,
  LayoutDashboard,
  ListChecks,
  LogOut,
  Menu,
  PanelLeftClose,
  PanelLeftOpen,
  Plus,
  RefreshCw,
  ShieldCheck,
  Settings2,
  X,
} from 'lucide-react'
import { BrandLogo } from '../components/ui/BrandLogo'
import {
  ActivityLogsScreen,
  AccountsScreen,
  DashboardLoading,
  MessageTemplatesScreen,
  OverviewScreen,
} from './dashboard/DashboardScreens'
import {
  AutomationBuilderScreen,
  AutomationListScreen,
} from './dashboard/AutomationScreens'
import {
  fetchDashboardData,
} from '../services/dashboardService'
import { ApiError as DashboardApiError } from '../services/http'
import {
  disconnectInstagramAccount,
  beginInstagramOAuth,
  verifyInstagramAccount,
} from '../services/instagramService'
import { signOut } from '../services/authService'
import {
  createAutomationRule,
  deleteAutomationRule,
  fetchAutomationRule,
  fetchAutomationRules,
  setAutomationRuleActive,
  updateAutomationRule,
} from '../services/automationRuleService'
import { fetchDeliveryHistory } from '../services/deliveryService'
import {
  getDashboardPath,
  resolveDashboardScreen,
} from '../routes/dashboardRoutes'
import {
  loadWorkspace,
  saveWorkspace,
} from '../dashboard/dashboardStorage'

const navigationItems = [
  { id: 'overview', label: 'Overview', icon: LayoutDashboard },
  { id: 'automations', label: 'Automations', icon: ListChecks },
  { id: 'accounts', label: 'Accounts', icon: Camera },
  { id: 'builder', label: 'Automation builder', icon: Settings2 },
  { id: 'activity', label: 'Activity logs', icon: Activity },
]

function getOAuthNotice() {
  const query = new URLSearchParams(window.location.search)
  const oauth = query.get('oauth')

  if (oauth === 'success') {
    const username = query.get('username')
    return {
      type: 'success',
      message: username
        ? `Instagram account${username.includes(',') ? 's' : ''} connected: ${username
            .split(',')
            .map((name) => `@${name}`)
            .join(', ')}`
        : 'Your Instagram account is connected.',
    }
  }

  if (oauth !== 'error') return null

  const messages = {
    account_conflict:
      'This Instagram account is already connected to another workspace.',
    authorization_failed: 'Instagram authorization could not be completed.',
    cancelled: 'Instagram authorization was cancelled.',
    connection_failed: 'We could not connect Instagram. Please try again.',
    invalid_state:
      'Your connection attempt expired. Please start the Instagram connection again.',
    meta_api_error: 'Meta could not complete the request. Please try again.',
    no_accounts_found:
      'No Instagram Creator or Business account was found for this login.',
  }

  return {
    type: 'error',
    message:
      messages[query.get('reason')] ||
      'We could not connect Instagram. Please try again.',
  }
}

function createId() {
  return globalThis.crypto?.randomUUID?.() || `${Date.now()}-${Math.random()}`
}

function DashboardNavigation({ activeScreen, onNavigate, collapsed = false }) {
  return (
    <nav aria-label="Dashboard sections" className="space-y-1">
      {navigationItems.map(({ id, label, icon: Icon }) => {
        const active = activeScreen === id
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
  activeScreen,
  onNavigate,
  onCreateAutomation,
  user,
  accounts,
  onSignOut,
  isSigningOut,
  collapsed = false,
  mobile = false,
  onClose,
}) {
  return (
    <aside
      className={`flex h-full min-h-0 flex-col rounded-2xl border border-zinc-200/80 bg-[#FAF9F6] p-3 shadow-sm transition-[width] duration-200 ${
        mobile ? 'overflow-y-auto' : 'overflow-hidden'
      }`}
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

      <button
        type="button"
        onClick={onCreateAutomation}
        title={collapsed ? 'New automation' : undefined}
        className={`mb-4 flex w-full items-center justify-center gap-2 rounded-xl bg-zinc-900 px-3 py-2.5 text-sm font-semibold text-white shadow-sm transition hover:bg-zinc-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-700 ${
          collapsed ? 'px-2' : ''
        }`}
      >
        <Plus className="h-4 w-4 shrink-0" />
        {!collapsed && <span>New automation</span>}
      </button>

      <DashboardNavigation
        activeScreen={activeScreen}
        onNavigate={onNavigate}
        collapsed={collapsed}
      />

      <div className="mt-auto pt-5">
        <div
          className={`mb-2 rounded-xl border border-zinc-200 bg-white ${
            collapsed ? 'flex justify-center p-2' : 'p-3'
          }`}
          title={collapsed ? `${accounts.length} connected Instagram accounts` : undefined}
        >
          {collapsed ? (
            <Camera className="h-4 w-4 text-zinc-600" />
          ) : (
            <>
              <div className="flex items-center justify-between gap-2">
                <span className="inline-flex items-center gap-1.5 text-[11px] font-medium text-zinc-500">
                  <Camera className="h-3.5 w-3.5" />
                  Instagram
                </span>
                <span className="inline-flex items-center gap-1 text-[11px] font-semibold text-zinc-800">
                  {accounts.length > 0 && (
                    <Check className="h-3 w-3 text-emerald-700" />
                  )}
                  {accounts.length} connected
                </span>
              </div>
              <p className="mt-1 truncate text-[10px] text-zinc-400">
                {user?.email || 'No workspace email'}
              </p>
            </>
          )}
        </div>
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

export function DashboardPage({ initialScreen = 'overview' }) {
  const [user, setUser] = useState(null)
  const [accounts, setAccounts] = useState([])
  const [summary, setSummary] = useState(null)
  const [automations, setAutomations] = useState([])
  const [deliveryHistory, setDeliveryHistory] = useState({
    content: [],
    page: 0,
    totalElements: 0,
    totalPages: 0,
  })
  const [deliverySearchInput, setDeliverySearchInput] = useState('')
  const [deliveryStatus, setDeliveryStatus] = useState('')
  const [deliveryAccountId, setDeliveryAccountId] = useState('')
  const [deliveryPage, setDeliveryPage] = useState(0)
  const [deliveryRetry, setDeliveryRetry] = useState(0)
  const [isLoadingDeliveries, setIsLoadingDeliveries] = useState(false)
  const [deliveryError, setDeliveryError] = useState('')
  const [workspace, setWorkspace] = useState({
    templates: [],
    onboarding: { dmSentObserved: false, dismissed: false },
  })
  const [activeScreen, setActiveScreen] = useState(initialScreen)
  const [editingAutomation, setEditingAutomation] = useState(null)
  const [builderInitialMessage, setBuilderInitialMessage] = useState('')
  const [isLoading, setIsLoading] = useState(true)
  const [isLoadingAutomations, setIsLoadingAutomations] = useState(true)
  const [automationError, setAutomationError] = useState('')
  const [isRefreshing, setIsRefreshing] = useState(false)
  const [isMobileMenuOpen, setIsMobileMenuOpen] = useState(false)
  const [isSidebarCollapsed, setIsSidebarCollapsed] = useState(false)
  const [isSigningOut, setIsSigningOut] = useState(false)
  const [busyRuleId, setBusyRuleId] = useState(null)
  const [verifyingAccountId, setVerifyingAccountId] = useState(null)
  const [accountsNeedingReconnect, setAccountsNeedingReconnect] = useState([])
  const [error, setError] = useState('')
  const [actionError, setActionError] = useState('')
  const [successMessage, setSuccessMessage] = useState('')
  const [oauthNotice, setOauthNotice] = useState(getOAuthNotice)

  useEffect(() => {
    if (oauthNotice?.type !== 'success') return undefined
    const timer = window.setTimeout(() => setOauthNotice(null), 10000)
    return () => window.clearTimeout(timer)
  }, [oauthNotice])

  useEffect(() => {
    const handlePopState = () => {
      const screen = resolveDashboardScreen(window.location.pathname)
      if (!screen) return

      setActiveScreen(screen)
      if (screen !== 'builder') {
        setEditingAutomation(null)
        setBuilderInitialMessage('')
      }
      setIsMobileMenuOpen(false)
    }

    window.addEventListener('popstate', handlePopState)
    return () => window.removeEventListener('popstate', handlePopState)
  }, [])

  useEffect(() => {
    if (activeScreen !== 'activity') return undefined

    let cancelled = false
    const timer = window.setTimeout(async () => {
      setIsLoadingDeliveries(true)
      setDeliveryError('')
      try {
        const result = await fetchDeliveryHistory({
          page: deliveryPage,
          size: 20,
          status: deliveryStatus || undefined,
          accountId: deliveryAccountId || undefined,
          search: deliverySearchInput,
        })
        if (!cancelled) setDeliveryHistory(result)
      } catch (historyError) {
        if (!cancelled) setDeliveryError(historyError.message)
      } finally {
        if (!cancelled) setIsLoadingDeliveries(false)
      }
    }, 250)

    return () => {
      cancelled = true
      window.clearTimeout(timer)
    }
  }, [
    activeScreen,
    deliveryAccountId,
    deliveryPage,
    deliveryRetry,
    deliverySearchInput,
    deliveryStatus,
  ])

  useEffect(() => {
    let cancelled = false

    async function loadDashboard() {
      try {
        const result = await fetchDashboardData()
        if (cancelled) return

        if (result.accounts.length === 0) {
          window.location.replace('/connect-instagram')
          return
        }

        const rules = await fetchAutomationRules()
        if (cancelled) return

        const savedWorkspace = loadWorkspace(result.user.email)
        setUser(result.user)
        setAccounts(result.accounts)
        setSummary(result.summary)
        setAutomations(rules)
        setWorkspace({
          templates: savedWorkspace.templates,
          onboarding: savedWorkspace.onboarding,
        })
      } catch (loadError) {
        if (cancelled) return
        if (
          loadError instanceof DashboardApiError &&
          loadError.status === 401
        ) {
          window.location.assign('/login')
          return
        }
        setError(loadError.message)
        setAutomationError(loadError.message)
      } finally {
        if (!cancelled) {
          setIsLoading(false)
          setIsLoadingAutomations(false)
        }
      }
    }

    loadDashboard()
    return () => {
      cancelled = true
    }
  }, [])

  const persistWorkspace = useCallback(
    (nextWorkspace, message) => {
      try {
        if (!user?.email) {
          throw new Error('Your account could not be identified. Please sign in again.')
        }
        saveWorkspace(user.email, {
          templates: nextWorkspace.templates,
          onboarding: nextWorkspace.onboarding,
        })
        setWorkspace(nextWorkspace)
        setActionError('')
        setSuccessMessage(message)
        return true
      } catch (saveError) {
        setActionError(
          saveError.name === 'QuotaExceededError'
            ? 'Browser storage is full. Remove some saved dashboard data and try again.'
            : saveError.message,
        )
        return false
      }
    },
    [user],
  )

  const updateOnboarding = useCallback((updates) => {
    if (!user?.email) return
    const nextWorkspace = {
      ...workspace,
      onboarding: { ...workspace.onboarding, ...updates },
    }
    saveWorkspace(user.email, nextWorkspace)
    setWorkspace(nextWorkspace)
  }, [user, workspace])

  const handleDmSentObserved = useCallback(() => {
    if (!workspace.onboarding?.dmSentObserved) {
      updateOnboarding({ dmSentObserved: true })
    }
  }, [updateOnboarding, workspace.onboarding?.dmSentObserved])

  const refreshAccounts = async () => {
    setIsRefreshing(true)
    setError('')
    setAutomationError('')
    try {
      const result = await fetchDashboardData()
      if (result.accounts.length === 0) {
        window.location.replace('/connect-instagram')
        return
      }
      const rules = await fetchAutomationRules()
      setUser(result.user)
      setAccounts(result.accounts)
      setSummary(result.summary)
      setAutomations(rules)
      setIsLoadingAutomations(false)
    } catch (refreshError) {
      if (
        refreshError instanceof DashboardApiError &&
        refreshError.status === 401
      ) {
        window.location.assign('/login')
        return
      }
      setError(refreshError.message)
      setAutomationError(refreshError.message)
    } finally {
      setIsRefreshing(false)
    }
  }

  const navigate = (screen) => {
    if (screen !== 'builder') {
      setEditingAutomation(null)
      setBuilderInitialMessage('')
    }
    const path = getDashboardPath(screen)
    if (window.location.pathname !== path) {
      window.history.pushState({ dashboardScreen: screen }, '', path)
    }
    setActiveScreen(screen)
    setIsMobileMenuOpen(false)
    setActionError('')
    setSuccessMessage('')
  }

  const openBuilder = (automation = null, initialMessage = '') => {
    setEditingAutomation(automation)
    setBuilderInitialMessage(initialMessage)
    navigate('builder')
  }

  const handleSaveAutomation = async (form) => {
    setActionError('')
    try {
      const saved = editingAutomation
        ? await updateAutomationRule(editingAutomation.id, form)
        : await createAutomationRule(form)
      setAutomations((current) =>
        editingAutomation
          ? current.map((rule) => (rule.id === saved.id ? saved : rule))
          : [saved, ...current],
      )
      setEditingAutomation(null)
      setBuilderInitialMessage('')
      navigate('automations')
      setSuccessMessage(
        editingAutomation ? 'Automation changes saved.' : 'Automation created.',
      )
      return true
    } catch (saveError) {
      setActionError(saveError.message)
      return false
    }
  }

  const handleToggleAutomation = async (automation, active) => {
    if (busyRuleId !== null) return
    setActionError('')
    setBusyRuleId(automation.id)
    try {
      const saved = await setAutomationRuleActive(automation.id, active)
      setAutomations((current) =>
        current.map((rule) => (rule.id === saved.id ? saved : rule)),
      )
      setSuccessMessage(
        `Automation ${active ? 'activated' : 'deactivated'}.`,
      )
    } catch (toggleError) {
      setActionError(toggleError.message)
    } finally {
      setBusyRuleId(null)
    }
  }

  const handleDeleteAutomation = async (automation) => {
    if (busyRuleId !== null) return false
    if (!window.confirm(`Delete “${automation.name}”? This cannot be undone.`)) {
      return false
    }
    setActionError('')
    setBusyRuleId(automation.id)
    try {
      await deleteAutomationRule(automation.id)
      setAutomations((current) =>
        current.filter((item) => item.id !== automation.id),
      )
      setSuccessMessage('Automation deleted.')
      return true
    } catch (deleteError) {
      setActionError(deleteError.message)
      return false
    } finally {
      setBusyRuleId(null)
    }
  }

  const handleEditAutomation = async (automation) => {
    if (busyRuleId !== null) return
    setActionError('')
    setBusyRuleId(automation.id)
    try {
      const currentRule = await fetchAutomationRule(automation.id)
      openBuilder(currentRule)
    } catch (editError) {
      setActionError(editError.message)
    } finally {
      setBusyRuleId(null)
    }
  }

  const handleVerifyAccount = async (account) => {
    if (verifyingAccountId !== null) return
    setActionError('')
    setVerifyingAccountId(account.id)
    try {
      const result = await verifyInstagramAccount(account.igUserId)
      if (!result.verified) {
        setAccountsNeedingReconnect((current) => current.includes(account.id)
          ? current
          : [...current, account.id])
        setActionError(result.message || `@${account.username} could not be verified.`)
        return
      }
      setAccountsNeedingReconnect((current) => current.filter((id) => id !== account.id))
      setSuccessMessage(`@${account.username} verified with Instagram.`)
    } catch (verifyError) {
      setAccountsNeedingReconnect((current) => current.includes(account.id)
        ? current
        : [...current, account.id])
      setActionError(verifyError.message)
    } finally {
      setVerifyingAccountId(null)
    }
  }

  const handleDeliverySearchChange = useCallback((value) => {
    setDeliverySearchInput(value)
    setDeliveryPage(0)
  }, [])

  const handleDeliveryStatusChange = useCallback((value) => {
    setDeliveryStatus(value)
    setDeliveryPage(0)
  }, [])

  const handleDeliveryAccountChange = useCallback((value) => {
    setDeliveryAccountId(value)
    setDeliveryPage(0)
  }, [])

  const handleDeliveryPageChange = useCallback((page) => {
    setDeliveryPage(page)
  }, [])

  const retryDeliveryHistory = useCallback(() => {
    setDeliveryRetry((attempt) => attempt + 1)
  }, [])

  const handleSaveTemplate = (template) => {
    const savedTemplate = {
      ...template,
      id: template.id || createId(),
      updatedAt: new Date().toISOString(),
    }
    const exists = workspace.templates.some(
      (item) => item.id === savedTemplate.id,
    )
    const templates = exists
      ? workspace.templates.map((item) =>
          item.id === savedTemplate.id ? savedTemplate : item,
        )
      : [savedTemplate, ...workspace.templates]

    return persistWorkspace(
      { ...workspace, templates },
      exists ? 'Message template updated.' : 'Message template created.',
    )
  }

  const handleDeleteTemplate = (template) => {
    if (!window.confirm(`Delete the “${template.name}” template?`)) return
    persistWorkspace(
      {
        ...workspace,
        templates: workspace.templates.filter(
          (item) => item.id !== template.id,
        ),
      },
      'Message template deleted.',
    )
  }

  const handleDisconnectAccount = async (account) => {
    if (
      !window.confirm(
        `Disconnect @${account.username} from this workspace?`,
      )
    ) {
      return
    }

    setActionError('')
    try {
      await disconnectInstagramAccount(account.id)
      await refreshAccounts()
      setSuccessMessage(`@${account.username} disconnected.`)
    } catch (disconnectError) {
      setActionError(disconnectError.message)
    }
  }

  const handleSignOut = async () => {
    if (isSigningOut) return
    setActionError('')
    setIsSigningOut(true)
    try {
      await signOut()
      window.location.replace('/login')
    } catch (signOutError) {
      setActionError(signOutError.message)
      setIsSigningOut(false)
    }
  }

  const handleUseTemplate = (template) => {
    openBuilder(null, template.message)
  }

  const startNewTemplate = () => {
    navigate('templates')
    window.setTimeout(() => {
      document.getElementById('template-name')?.focus()
    }, 0)
  }

  const renderActiveScreen = () => {
    if (isLoading) return <DashboardLoading />
    if (error) {
      return (
        <div
          role="alert"
          className="rounded-2xl border border-red-200 bg-red-50 p-5 text-sm text-red-800"
        >
          <p>{error}</p>
          <button
            type="button"
            onClick={refreshAccounts}
            className="mt-3 inline-flex items-center gap-2 font-semibold underline underline-offset-4"
          >
            <RefreshCw className="h-3.5 w-3.5" />
            Try again
          </button>
        </div>
      )
    }

    switch (activeScreen) {
      case 'automations':
        return (
          <AutomationListScreen
            automations={automations}
            isLoading={isLoadingAutomations}
            onCreate={() => openBuilder()}
            onEdit={handleEditAutomation}
            onDelete={handleDeleteAutomation}
            onToggle={handleToggleAutomation}
            busyRuleId={busyRuleId}
            error={automationError}
            onRetry={refreshAccounts}
          />
        )
      case 'builder':
        return (
          <AutomationBuilderScreen
            key={editingAutomation?.id || 'new-automation'}
            automation={editingAutomation}
            accounts={accounts}
            templates={workspace.templates}
            onSave={handleSaveAutomation}
            onCancel={() => navigate('automations')}
            onCreateTemplate={startNewTemplate}
            onDelete={async (automation) => {
              const deleted = await handleDeleteAutomation(automation)
              if (deleted) {
                setEditingAutomation(null)
                navigate('automations')
                setSuccessMessage('Automation deleted.')
              }
            }}
            initialMessage={builderInitialMessage}
          />
        )
      case 'templates':
        return (
          <MessageTemplatesScreen
            templates={workspace.templates}
            onSave={handleSaveTemplate}
            onDelete={handleDeleteTemplate}
            onUse={handleUseTemplate}
          />
        )
      case 'accounts':
        return (
          <AccountsScreen
            accounts={accounts}
            onDisconnect={handleDisconnectAccount}
            onVerify={handleVerifyAccount}
            onConnectAnother={() => beginInstagramOAuth(window.location.pathname)}
            accountsNeedingReconnect={accountsNeedingReconnect}
            verifyingAccountId={verifyingAccountId}
          />
        )
      case 'activity':
        return (
          <ActivityLogsScreen
            deliveries={deliveryHistory.content}
            totalElements={deliveryHistory.totalElements}
            page={deliveryPage}
            totalPages={deliveryHistory.totalPages}
            search={deliverySearchInput}
            status={deliveryStatus}
            accountId={deliveryAccountId}
            accounts={accounts}
            isLoading={isLoadingDeliveries}
            error={deliveryError}
            onSearchChange={handleDeliverySearchChange}
            onStatusChange={handleDeliveryStatusChange}
            onAccountChange={handleDeliveryAccountChange}
            onPageChange={handleDeliveryPageChange}
            onRetry={retryDeliveryHistory}
          />
        )
      default:
        return (
          <OverviewScreen
            user={user}
            accounts={accounts}
            summary={summary}
            automations={automations}
            workspace={workspace}
            onOnboardingDismiss={() => updateOnboarding({ dismissed: true })}
            onDmSentObserved={handleDmSentObserved}
            onNavigate={navigate}
          />
        )
    }
  }

  return (
    <main className="paper-grid h-screen overflow-hidden bg-[#F7F4EE] px-4 text-zinc-900 sm:px-6">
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
              {navigationItems.find((item) => item.id === activeScreen)?.label ||
                'Creator workspace'}
            </p>
          </div>
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={refreshAccounts}
              disabled={isLoading || isRefreshing}
              aria-label="Refresh dashboard"
              className="rounded-full border border-zinc-300 bg-white/70 p-2.5 text-zinc-600 transition hover:bg-white hover:text-zinc-950 disabled:opacity-50"
            >
              <RefreshCw
                className={`h-4 w-4 ${
                  isRefreshing ? 'animate-spin' : ''
                }`}
              />
            </button>
            <button
              type="button"
              onClick={() => setIsMobileMenuOpen((open) => !open)}
              aria-expanded={isMobileMenuOpen}
              aria-label={
                isMobileMenuOpen ? 'Close dashboard menu' : 'Open dashboard menu'
              }
              className="rounded-full border border-zinc-300 bg-white/70 p-2.5 text-zinc-600 transition hover:bg-white hover:text-zinc-950 lg:hidden"
            >
              {isMobileMenuOpen ? (
                <X className="h-4 w-4" />
              ) : (
                <Menu className="h-4 w-4" />
              )}
            </button>
            <div className="flex items-center gap-2 rounded-full border border-zinc-200 bg-white/70 py-1.5 pl-1.5 pr-2 sm:pr-3">
              <span className="flex h-7 w-7 items-center justify-center rounded-full bg-emerald-100 text-xs font-bold uppercase text-emerald-800">
                {user?.email?.[0] || 'C'}
              </span>
              <span className="hidden max-w-48 sm:block">
                <span className="block text-[10px] font-medium leading-4 text-zinc-500">
                  My Workspace
                </span>
                <span className="block truncate text-xs font-semibold leading-4 text-zinc-700">
                  {user?.email || 'Creator account'}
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
            <div
              className="h-full w-full max-w-sm"
              onClick={(event) => event.stopPropagation()}
            >
              <WorkspaceSidebar
                activeScreen={activeScreen}
                onNavigate={navigate}
                onCreateAutomation={() => openBuilder()}
                user={user}
                accounts={accounts}
                onSignOut={handleSignOut}
                isSigningOut={isSigningOut}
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
            <WorkspaceSidebar
              activeScreen={activeScreen}
              onNavigate={navigate}
              onCreateAutomation={() => openBuilder()}
              user={user}
              accounts={accounts}
              onSignOut={handleSignOut}
              isSigningOut={isSigningOut}
              collapsed={isSidebarCollapsed}
            />
          </div>

          <section className="min-h-0 min-w-0 overflow-y-auto overscroll-contain px-1 py-3">
            {oauthNotice && (
              <div
                role={oauthNotice.type === 'error' ? 'alert' : 'status'}
                className={`mb-5 flex items-start gap-3 rounded-2xl border px-4 py-3 text-sm ${
                  oauthNotice.type === 'success'
                    ? 'border-emerald-200 bg-emerald-50 text-emerald-900'
                    : 'border-red-200 bg-red-50 text-red-800'
                }`}
              >
                {oauthNotice.message}
              </div>
            )}
            {actionError && (
              <div
                role="alert"
                className="mb-5 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800"
              >
                {actionError}
              </div>
            )}
            {successMessage && (
              <div
                role="status"
                className="mb-5 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-900"
              >
                {successMessage}
              </div>
            )}
            {renderActiveScreen()}
            <footer className="mt-8 flex flex-col gap-2 border-t border-zinc-200/80 py-4 text-xs text-zinc-500 sm:flex-row sm:items-center sm:justify-between">
              <span>Influexa creator workspace</span>
              <span className="inline-flex items-center gap-1.5">
                <ShieldCheck className="h-3.5 w-3.5 text-emerald-700" />
                Secure Instagram connection
              </span>
            </footer>
          </section>
        </div>
      </div>
    </main>
  )
}
