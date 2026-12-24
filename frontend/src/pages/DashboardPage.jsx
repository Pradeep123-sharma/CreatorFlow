import { useCallback, useEffect, useRef, useState } from 'react'
import {
  ArrowLeftRight,
  Activity,
  Camera,
  Check,
  LayoutDashboard,
  ListChecks,
  Plus,
  RefreshCw,
  ShieldCheck,
  Settings2,
  CreditCard,
  ReceiptText,
  BadgeDollarSign,
  SlidersHorizontal,
  BookOpen,
} from 'lucide-react'
import { DashboardShell } from '../components/dashboard/DashboardShell'
import {
  ActivityLogsScreen,
  AccountsScreen,
  DashboardLoading,
  MessageTemplatesScreen,
  OverviewScreen,
} from './dashboard/DashboardScreens'
import { PredefinedTemplatesScreen } from './dashboard/PredefinedTemplatesScreen'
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
import { PLAYBOOKS } from '../data/landingData'
import {
  clearPendingPlaybook,
  getPendingPlaybookId,
} from '../data/playbookTemplateStorage'
import {
  MySubscriptionScreen,
  PaymentHistoryScreen,
  PlansPricingScreen,
  SubscriptionExpiryReminder,
} from './dashboard/BillingScreens'
import { AccountSettingsScreen } from './dashboard/AccountSettingsScreen'
import { ACCOUNT_PROFILE_UPDATED_EVENT } from '../services/accountSettingsService'
import { getUserDisplayName } from '../components/dashboard/userDisplayName'

const navigationItems = [
  { id: 'overview', label: 'Overview', icon: LayoutDashboard },
  { id: 'automations', label: 'Automations', icon: ListChecks },
  { id: 'accounts', label: 'Accounts', icon: Camera },
  { id: 'builder', label: 'Automation builder', icon: Settings2 },
  { id: 'predefined-templates', label: 'Predefined Templates', icon: BookOpen },
  { id: 'activity', label: 'Activity logs', icon: Activity },
  { id: 'plans', label: 'Plans & Pricing', icon: BadgeDollarSign },
  { id: 'subscription', label: 'My Subscription', icon: CreditCard },
  { id: 'payments', label: 'Payment History', icon: ReceiptText },
  { id: 'settings', label: 'Account settings', icon: SlidersHorizontal },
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

export function DashboardPage({ initialScreen = 'overview' }) {
  const initialScreenOnMount = useRef(initialScreen)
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
  const [selectedPlaybook, setSelectedPlaybook] = useState(() => {
    const pendingId = getPendingPlaybookId()
    return PLAYBOOKS.find((playbook) => playbook.id === pendingId) || null
  })
  const [isLoading, setIsLoading] = useState(true)
  const [isLoadingAutomations, setIsLoadingAutomations] = useState(true)
  const [automationError, setAutomationError] = useState('')
  const [isRefreshing, setIsRefreshing] = useState(false)
  const [isMobileMenuOpen, setIsMobileMenuOpen] = useState(false)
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
    const handleProfileUpdated = (event) => {
      setUser((currentUser) => currentUser
        ? { ...currentUser, ...event.detail }
        : currentUser)
    }
    window.addEventListener(ACCOUNT_PROFILE_UPDATED_EVENT, handleProfileUpdated)
    return () => window.removeEventListener(ACCOUNT_PROFILE_UPDATED_EVENT, handleProfileUpdated)
  }, [])

  useEffect(() => {
    const handlePopState = () => {
      const screen = resolveDashboardScreen(window.location.pathname)
      if (!screen) {
        setSelectedPlaybook(null)
        clearPendingPlaybook()
        return
      }

      setActiveScreen(screen)
      if (screen !== 'builder') {
        setEditingAutomation(null)
        setBuilderInitialMessage('')
        setSelectedPlaybook(null)
        clearPendingPlaybook()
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

        if (
          result.accounts.length === 0 &&
          !['settings', 'predefined-templates'].includes(initialScreenOnMount.current)
        ) {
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
        const pendingTemplateId = getPendingPlaybookId()
        const pendingPlaybook = PLAYBOOKS.find(
          (playbook) => playbook.id === pendingTemplateId,
        )
        if (pendingTemplateId && !pendingPlaybook) {
          clearPendingPlaybook()
        }
        if (pendingPlaybook) {
          setSelectedPlaybook(pendingPlaybook)
          if (initialScreenOnMount.current !== 'builder') {
            window.history.replaceState(
              { dashboardScreen: 'builder' },
              '',
              getDashboardPath('builder'),
            )
            setActiveScreen('builder')
          }
        }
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
      if (activeScreen === 'builder' && selectedPlaybook) {
        clearPendingPlaybook()
        setSelectedPlaybook(null)
      }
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

  const openBuilder = (
    automation = null,
    initialMessage = '',
    initialTemplate = null,
  ) => {
    setEditingAutomation(automation)
    setBuilderInitialMessage(initialMessage)
    setSelectedPlaybook(initialTemplate)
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
      setSelectedPlaybook(null)
      clearPendingPlaybook()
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

  const handleUsePlaybook = (playbook) => {
    openBuilder(null, '', playbook)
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
            key={editingAutomation?.id || selectedPlaybook?.id || 'new-automation'}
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
            initialTemplate={selectedPlaybook}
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
      case 'predefined-templates':
        return <PredefinedTemplatesScreen onUseTemplate={handleUsePlaybook} />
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
      case 'plans':
        return <PlansPricingScreen user={user} />
      case 'subscription':
        return <MySubscriptionScreen user={user} onNavigate={navigate} />
      case 'payments':
        return <PaymentHistoryScreen user={user} />
      case 'settings':
        return <AccountSettingsScreen />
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
    <DashboardShell
      user={user}
      items={navigationItems}
      activeItem={activeScreen}
      onNavigate={navigate}
      workspaceLabel="My Workspace"
      sidebarAction={(collapsed) => (
        <button
          type="button"
          onClick={() => openBuilder()}
          title={collapsed ? 'New automation' : undefined}
          className={`mb-4 flex w-full items-center justify-center gap-2 rounded-xl bg-zinc-900 px-3 py-2.5 text-sm font-semibold text-white shadow-sm transition hover:bg-zinc-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-700 ${
            collapsed ? 'px-2' : ''
          }`}
        >
          <Plus className="h-4 w-4 shrink-0" />
          {!collapsed && <span>New automation</span>}
        </button>
      )}
      sidebarDetails={(collapsed) => (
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
                <span className="inline-flex items-center gap-1.5 text-[11px] font-medium text-zinc-900">
                  <Camera className="h-3.5 w-3.5" />
                  Instagram
                </span>
                <span className="inline-flex items-center gap-1 text-[11px] font-semibold text-zinc-800">
                  {accounts.length > 0 && <Check className="h-3 w-3 text-emerald-700" />}
                  {accounts.length} connected
                </span>
              </div>
              <p className="mt-1 truncate text-[12px] text-zinc-900 font-semibold">
                {getUserDisplayName(user, 'Creator account')}
              </p>
            </>
          )}
        </div>
      )}
      workspaceSwitch={user?.role === 'ADMIN' ? {
        href: '/admin',
        label: 'Switch to Admin Panel',
        icon: <ArrowLeftRight className="h-4 w-4 shrink-0" />,
        onClick: () => {
          window.history.pushState({}, '', '/admin')
          window.dispatchEvent(new PopStateEvent('popstate'))
        },
      } : null}
      onSignOut={handleSignOut}
      isSigningOut={isSigningOut}
      mobileMenuOpen={isMobileMenuOpen}
      onMobileMenuOpenChange={setIsMobileMenuOpen}
      headerAction={
        <button
          type="button"
          onClick={refreshAccounts}
          disabled={isLoading || isRefreshing}
          aria-label="Refresh dashboard"
          className="rounded-full border border-zinc-300 bg-white/70 p-2.5 text-zinc-600 transition hover:bg-white hover:text-zinc-950 disabled:opacity-50"
        >
          <RefreshCw className={`h-4 w-4 ${isRefreshing ? 'animate-spin' : ''}`} />
        </button>
      }
      footer={
        <footer className="mt-8 flex flex-col gap-2 border-t border-zinc-200/80 py-4 text-xs text-zinc-500 sm:flex-row sm:items-center sm:justify-between">
          <span>Influexa creator workspace</span>
          <span className="inline-flex items-center gap-1.5">
            <ShieldCheck className="h-3.5 w-3.5 text-emerald-700" />
            Secure Instagram connection
          </span>
        </footer>
      }
    >
      <SubscriptionExpiryReminder onNavigate={navigate} />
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
        <div role="alert" className="mb-5 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800">
          {actionError}
        </div>
      )}
      {successMessage && (
        <div role="status" className="mb-5 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-900">
          {successMessage}
        </div>
      )}
      {renderActiveScreen()}
    </DashboardShell>
  )
}
