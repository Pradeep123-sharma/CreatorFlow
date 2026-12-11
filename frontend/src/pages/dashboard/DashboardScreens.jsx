import { useState } from 'react'
import {
  Activity,
  AlertCircle,
  ArrowLeft,
  ArrowRight,
  Camera,
  Check,
  CheckCircle2,
  Clapperboard,
  Clock3,
  Edit3,
  FileText,
  Image,
  MessageCircle,
  MessageSquare,
  Plus,
  Play,
  Search,
  ShieldCheck,
  Trash2,
  Unplug,
  Users,
  Zap,
} from 'lucide-react'
import {
  CreateAction,
  EmptyState,
  InlineLink,
  PageHeading,
  Panel,
  PrimaryButton,
  SecondaryButton,
  StatusBadge,
  TableEmptyRow,
  Toggle,
} from '../../components/dashboard/DashboardPrimitives'

const dateFormatter = new Intl.DateTimeFormat(undefined, {
  year: 'numeric',
  month: 'short',
  day: 'numeric',
})

function formatDate(value) {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '—' : dateFormatter.format(date)
}

function formatTokenExpiry(value, expired) {
  if (expired) return 'Token expired'
  if (!value) return 'Expiry not provided'
  const date = new Date(value)
  return Number.isNaN(date.getTime())
    ? 'Expiry unavailable'
    : `Expires ${formatDate(value)}`
}

function MetricCard({ label, value, note, icon: Icon, tone }) {
  const iconTones = {
    green: 'bg-emerald-100 text-emerald-800',
    violet: 'bg-violet-100 text-violet-800',
    amber: 'bg-amber-100 text-amber-800',
  }

  return (
    <Panel className="p-5">
      <div className="flex items-start justify-between">
        <p className="text-sm font-medium text-zinc-600">{label}</p>
        <span
          className={`flex h-10 w-10 items-center justify-center rounded-xl ${
            iconTones[tone]
          }`}
        >
          <Icon className="h-5 w-5" />
        </span>
      </div>
      <p className="mt-5 text-3xl font-semibold tracking-tight text-zinc-950">
        {value}
      </p>
      <p className="mt-1 text-xs text-zinc-500">{note}</p>
    </Panel>
  )
}

function AccountList({ accounts, onDisconnect }) {
  if (accounts.length === 0) {
    return (
      <EmptyState
        title="Connect your Instagram"
        description="Connect a Creator or Business account to get your studio ready for automation."
        icon={Camera}
      >
        <a
          href="/api/instagram/connect"
          className="inline-flex items-center gap-2 rounded-full bg-zinc-900 px-5 py-3 text-sm font-semibold text-white transition hover:bg-zinc-800"
        >
          <Plus className="h-4 w-4" />
          Connect account
        </a>
      </EmptyState>
    )
  }

  return (
    <ul className="divide-y divide-zinc-100">
      {accounts.map((account) => (
        <li
          key={account.id}
          className="flex flex-col gap-4 py-4 first:pt-0 last:pb-0 sm:flex-row sm:items-center sm:justify-between"
        >
          <div className="flex min-w-0 items-center gap-3">
            <span className="flex h-11 w-11 shrink-0 items-center justify-center rounded-2xl bg-gradient-to-br from-fuchsia-100 via-rose-100 to-amber-100 text-fuchsia-800">
              <Camera className="h-5 w-5" />
            </span>
            <div className="min-w-0">
              <p className="truncate text-sm font-semibold text-zinc-900">
                @{account.username}
              </p>
              <p className="mt-1 flex items-center gap-1.5 text-xs text-zinc-500">
                {account.tokenExpired ? (
                  <AlertCircle className="h-3.5 w-3.5 text-amber-700" />
                ) : (
                  <Clock3 className="h-3.5 w-3.5" />
                )}
                {formatTokenExpiry(account.tokenExpiresAt, account.tokenExpired)}
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={() => onDisconnect(account)}
            className="inline-flex items-center gap-2 self-start rounded-full border border-zinc-300 px-3.5 py-2 text-xs font-semibold text-zinc-600 transition hover:border-red-300 hover:bg-red-50 hover:text-red-800 sm:self-auto"
          >
            <Unplug className="h-3.5 w-3.5" />
            Disconnect
          </button>
        </li>
      ))}
    </ul>
  )
}

export function OverviewScreen({
  user,
  accounts,
  summary,
  onDisconnectAccount,
  onNavigate,
}) {
  const recentDeliveries = summary?.recentDeliveries || []
  const metrics = [
    ['Connected accounts', summary?.connectedAccountsCount, Users, 'green'],
    ['Total automations', summary?.totalRulesCount, Zap, 'violet'],
    ['Active automations', summary?.activeRulesCount, Activity, 'amber'],
    ['Webhook events', summary?.totalWebhookEventsCount, MessageCircle, 'green'],
    ['Processed events', summary?.processedWebhookEventsCount, Check, 'violet'],
    ['Skipped events', summary?.skippedWebhookEventsCount, Clock3, 'amber'],
    ['Failed events', summary?.failedWebhookEventsCount, AlertCircle, 'amber'],
    ['Pending events', summary?.pendingWebhookEventsCount, Clock3, 'green'],
    ['Accepted replies', summary?.acceptedRepliesCount, MessageSquare, 'violet'],
    ['Failed deliveries', summary?.failedDeliveriesCount, AlertCircle, 'amber'],
    ['Unknown deliveries', summary?.unknownDeliveriesCount, AlertCircle, 'amber'],
    ['Skipped deliveries', summary?.skippedDeliveriesCount, Clock3, 'green'],
    ['Pending deliveries', summary?.pendingDeliveriesCount, Clock3, 'violet'],
  ]

  return (
    <div className="space-y-7">
      <PageHeading
        eyebrow="Your workspace"
        title="Good to see you"
        description={`Your Instagram studio at a glance${
          user?.email ? `, ${user.email}` : ''
        }.`}
        action={
          <CreateAction onClick={() => onNavigate('builder')}>
            New automation
          </CreateAction>
        }
      />

      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        {metrics.map(([label, value, icon, tone]) => (
          <MetricCard
            key={label}
            label={label}
            value={value ?? 0}
            note="Live backend data"
            icon={icon}
            tone={tone}
          />
        ))}
      </div>

      <Panel
        title="Connected accounts"
        description="Instagram profiles linked to your workspace."
        action={
          <a
            href="/api/instagram/connect"
            className="inline-flex items-center gap-1.5 text-xs font-semibold text-emerald-800 hover:text-emerald-950"
          >
            <Plus className="h-3.5 w-3.5" />
            Add account
          </a>
        }
      >
        <AccountList accounts={accounts} onDisconnect={onDisconnectAccount} />
      </Panel>

      <div className="grid gap-4 lg:grid-cols-2">
        <Panel
          title="Recent deliveries"
          description="The latest delivery records returned by your dashboard API."
          action={
            <InlineLink onClick={() => onNavigate('activity')}>
              View activity
            </InlineLink>
          }
        >
          {recentDeliveries.length === 0 ? (
            <div className="rounded-xl bg-[#FAF9F6] p-4 text-sm text-zinc-600">
              No delivery records have been returned yet.
            </div>
          ) : (
            <ul className="divide-y divide-zinc-100">
              {recentDeliveries.slice(0, 5).map((delivery) => (
                <li
                  key={delivery.id}
                  className="flex items-center justify-between gap-3 py-3 first:pt-0 last:pb-0"
                >
                  <div className="min-w-0">
                    <p className="truncate text-sm font-semibold text-zinc-900">
                      {delivery.automationRuleName || 'Private reply'}
                    </p>
                    <p className="mt-1 truncate text-xs text-zinc-500">
                      @{delivery.instagramUsername || 'Instagram'} ·{' '}
                      {delivery.commenterUsername
                        ? `@${delivery.commenterUsername}`
                        : delivery.commentText || 'Comment'}
                    </p>
                  </div>
                  <span className="shrink-0 rounded-full bg-zinc-100 px-2.5 py-1 text-[10px] font-semibold text-zinc-700">
                    {delivery.status}
                  </span>
                </li>
              ))}
            </ul>
          )}
        </Panel>
        <Panel
          title="A good place to start"
          description="Create a supported comment keyword rule for a connected account."
        >
          <div className="flex items-center justify-between gap-4 rounded-xl bg-[#FAF9F6] p-4">
            <div>
              <p className="text-sm font-semibold text-zinc-900">
                Set up your first automation
              </p>
              <p className="mt-1 text-xs text-zinc-500">
                One keyword, an optional post ID, and a private reply.
              </p>
            </div>
            <button
              type="button"
              onClick={() => onNavigate('builder')}
              aria-label="Create your first automation"
              className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-zinc-900 text-white transition hover:bg-zinc-700"
            >
              <ArrowRight className="h-4 w-4" />
            </button>
          </div>
        </Panel>
      </div>

      <p className="flex items-center gap-2 text-xs text-zinc-500">
        <ShieldCheck className="h-4 w-4 text-emerald-700" />
        Your Instagram password is never shared with Influexa.
      </p>
    </div>
  )
}

export function AccountsScreen({
  accounts,
  onDisconnect,
  onVerify,
  verifyingAccountId,
}) {
  return (
    <div className="space-y-7">
      <PageHeading
        eyebrow="Connected channels"
        title="Instagram accounts"
        description="Manage the Creator and Business profiles connected to your workspace."
        action={
          <a
            href="/api/instagram/connect"
            className="inline-flex items-center gap-2 rounded-full bg-zinc-900 px-5 py-3 text-sm font-semibold text-white transition hover:bg-zinc-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-700"
          >
            <Plus className="h-4 w-4" />
            Connect account
          </a>
        }
      />

      {accounts.length === 0 ? (
        <EmptyState
          title="No Instagram accounts yet"
          description="Connect a Creator or Business profile to start setting up your studio."
          icon={Camera}
          action={
            <a
              href="/api/instagram/connect"
              className="inline-flex items-center gap-2 rounded-full bg-zinc-900 px-5 py-3 text-sm font-semibold text-white transition hover:bg-zinc-800"
            >
              <Plus className="h-4 w-4" />
              Connect Instagram
            </a>
          }
        />
      ) : (
        <>
          <p className="text-sm text-zinc-600">
            {accounts.length} connected {accounts.length === 1 ? 'account' : 'accounts'}
          </p>
          <div className="grid gap-4 xl:grid-cols-2">
            {accounts.map((account) => (
              <Panel key={account.id} className="p-5">
                <div className="flex items-start justify-between gap-4">
                  <div className="flex min-w-0 items-center gap-3">
                    <span className="flex h-12 w-12 shrink-0 items-center justify-center rounded-2xl bg-gradient-to-br from-fuchsia-100 via-rose-100 to-amber-100 text-fuchsia-800">
                      <Camera className="h-5 w-5" />
                    </span>
                    <div className="min-w-0">
                      <h2 className="truncate text-sm font-semibold text-zinc-950">
                        @{account.username}
                      </h2>
                      <p className="mt-1 text-xs text-zinc-500">
                        Instagram Creator or Business
                      </p>
                    </div>
                  </div>
                  <StatusBadge active={!account.tokenExpired}>
                    {account.tokenExpired ? 'Reconnect needed' : 'Connected'}
                  </StatusBadge>
                </div>
                <div className="mt-5 flex flex-wrap items-center justify-between gap-3 border-t border-zinc-100 pt-4">
                  <p className="text-xs text-zinc-500">
                    {formatTokenExpiry(
                      account.tokenExpiresAt,
                      account.tokenExpired,
                    )}
                  </p>
                  <div className="flex flex-wrap gap-2">
                    <button
                      type="button"
                      onClick={() => onVerify(account)}
                      disabled={String(verifyingAccountId) === String(account.id)}
                      className="inline-flex items-center gap-2 rounded-full border border-emerald-200 px-3.5 py-2 text-xs font-semibold text-emerald-800 transition hover:bg-emerald-50"
                    >
                      <ShieldCheck className="h-3.5 w-3.5" />
                      {String(verifyingAccountId) === String(account.id)
                        ? 'Verifying…'
                        : 'Verify'}
                    </button>
                    <button
                      type="button"
                      onClick={() => onDisconnect(account)}
                      className="inline-flex items-center gap-2 rounded-full border border-zinc-300 px-3.5 py-2 text-xs font-semibold text-zinc-600 transition hover:border-red-300 hover:bg-red-50 hover:text-red-800"
                    >
                      <Unplug className="h-3.5 w-3.5" />
                      Disconnect
                    </button>
                  </div>
                </div>
              </Panel>
            ))}
          </div>
        </>
      )}
    </div>
  )
}

const mockContent = [
  {
    id: 'reel-studio-morning',
    type: 'Reel',
    title: 'A slow studio morning',
    image:
      'https://images.unsplash.com/photo-1490750967868-88aa4486c946?auto=format&fit=crop&w=900&q=80',
  },
  {
    id: 'post-market-bowl',
    type: 'Post',
    title: 'Fresh from the market',
    image:
      'https://images.unsplash.com/photo-1498837167922-ddd27525d352?auto=format&fit=crop&w=900&q=80',
  },
  {
    id: 'reel-golden-hour',
    type: 'Reel',
    title: 'Golden hour reset',
    image:
      'https://images.unsplash.com/photo-1470252649378-9c29740c9fa8?auto=format&fit=crop&w=900&q=80',
  },
  {
    id: 'post-weekend-away',
    type: 'Post',
    title: 'A weekend away',
    image:
      'https://images.unsplash.com/photo-1500530855697-b586d89ba3ee?auto=format&fit=crop&w=900&q=80',
  },
  {
    id: 'reel-everyday-style',
    type: 'Reel',
    title: 'Everyday style notes',
    image:
      'https://images.unsplash.com/photo-1529139574466-a303027c1d8b?auto=format&fit=crop&w=900&q=80',
  },
  {
    id: 'post-coffee-break',
    type: 'Post',
    title: 'The perfect coffee break',
    image:
      'https://images.unsplash.com/photo-1495474472287-4d71bcdd2085?auto=format&fit=crop&w=900&q=80',
  },
]

const contentFilters = ['All', 'Reels', 'Posts']

export function ContentPickerScreen({ selectedIds, onToggleSelection }) {
  const [filter, setFilter] = useState('All')
  const filteredContent = mockContent.filter(
    (content) =>
      filter === 'All' ||
      content.type.toLowerCase() === filter.slice(0, -1).toLowerCase(),
  )

  return (
    <div className="space-y-7">
      <PageHeading
        eyebrow="Content picker"
        title="Choose your content"
        description="Preview the existing Reels and Posts selection interface."
      />

      <Panel>
        <p
          role="status"
          className="mb-5 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-xs leading-5 text-amber-950"
        >
          This picker currently uses sample content. The backend does not expose
          a media-list endpoint, so these selections are not saved to Instagram
          automations.
        </p>
        <div className="mb-5 flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
          <div>
            <h2 className="text-sm font-bold text-zinc-900">
              Your Instagram content
            </h2>
            <p className="mt-1 text-xs text-zinc-500" aria-live="polite">
              {selectedIds.length} selected
            </p>
          </div>
          <div className="flex gap-2" aria-label="Filter content">
            {contentFilters.map((contentFilter) => (
              <button
                type="button"
                key={contentFilter}
                onClick={() => setFilter(contentFilter)}
                aria-pressed={filter === contentFilter}
                className={`rounded-full px-3.5 py-2 text-xs font-semibold transition ${
                  filter === contentFilter
                    ? 'bg-zinc-900 text-white'
                    : 'border border-zinc-200 bg-white text-zinc-600 hover:bg-zinc-50'
                }`}
              >
                {contentFilter}
              </button>
            ))}
          </div>
        </div>

        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
          {filteredContent.map((content) => {
            const selected = selectedIds.includes(content.id)
            const TypeIcon = content.type === 'Reel' ? Clapperboard : Image

            return (
              <article
                key={content.id}
                className={`overflow-hidden rounded-2xl border bg-white transition ${
                  selected
                    ? 'border-emerald-600 ring-2 ring-emerald-600/20'
                    : 'border-zinc-200 hover:border-zinc-300'
                }`}
              >
                <div className="relative aspect-[4/3] overflow-hidden bg-gradient-to-br from-emerald-100 via-amber-50 to-rose-100">
                  <img
                    src={content.image}
                    alt={content.title}
                    loading="lazy"
                    className="h-full w-full object-cover transition duration-300 hover:scale-105"
                  />
                  <span className="absolute left-3 top-3 inline-flex items-center gap-1.5 rounded-full bg-white/95 px-2.5 py-1.5 text-[11px] font-semibold text-zinc-800 shadow-sm">
                    <TypeIcon className="h-3.5 w-3.5" />
                    {content.type}
                  </span>
                  {content.type === 'Reel' && (
                    <span className="absolute bottom-3 right-3 flex h-8 w-8 items-center justify-center rounded-full bg-black/55 text-white">
                      <Play className="h-4 w-4 fill-current" />
                    </span>
                  )}
                  {selected && (
                    <span className="absolute right-3 top-3 flex h-7 w-7 items-center justify-center rounded-full bg-emerald-700 text-white shadow-sm">
                      <Check className="h-4 w-4" />
                    </span>
                  )}
                </div>
                <div className="flex items-center justify-between gap-3 p-3.5">
                  <h3 className="min-w-0 truncate text-sm font-semibold text-zinc-900">
                    {content.title}
                  </h3>
                  <button
                    type="button"
                    onClick={() => onToggleSelection(content.id)}
                    aria-pressed={selected}
                    className={`inline-flex shrink-0 items-center gap-1.5 rounded-full px-3 py-2 text-xs font-semibold transition focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-700 ${
                      selected
                        ? 'bg-emerald-100 text-emerald-900 hover:bg-emerald-200'
                        : 'bg-zinc-900 text-white hover:bg-zinc-700'
                    }`}
                  >
                    {selected && <Check className="h-3.5 w-3.5" />}
                    {selected ? 'Selected' : 'Select'}
                  </button>
                </div>
              </article>
            )
          })}
        </div>
      </Panel>
    </div>
  )
}

export function AutomationListScreen({
  automations,
  onCreate,
  onEdit,
  onDelete,
  onToggle,
}) {
  const [query, setQuery] = useState('')
  const filteredAutomations = automations.filter((automation) => {
    const searchText =
      `${automation.name} ${automation.triggerType} ${automation.keywords.join(' ')}`.toLowerCase()
    return searchText.includes(query.trim().toLowerCase())
  })

  return (
    <div className="space-y-7">
      <PageHeading
        eyebrow="Engagement"
        title="Automations"
        description="Create and manage the rules behind your Instagram replies."
        action={<CreateAction onClick={onCreate} />}
      />
      <Panel
        title={`${automations.length} saved ${
          automations.length === 1 ? 'automation' : 'automations'
        }`}
        description="Automation settings are currently saved in this browser only."
      >
        <label className="mb-4 flex max-w-sm items-center gap-2 rounded-xl border border-zinc-200 bg-white px-3.5 py-2.5 text-sm text-zinc-500 focus-within:border-emerald-700">
          <Search className="h-4 w-4" />
          <input
            type="search"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder="Search automations"
            className="w-full bg-transparent text-sm text-zinc-900 outline-none placeholder:text-zinc-400"
          />
        </label>

        {automations.length === 0 ? (
          <EmptyState
            title="Your automations start here"
            description="Build your first rule by choosing a trigger, a post or story scope, and a reply."
            action={<CreateAction onClick={onCreate} />}
            icon={Zap}
          />
        ) : (
          <div className="overflow-x-auto rounded-xl border border-zinc-200">
            <table className="w-full min-w-[760px] text-left text-sm">
              <thead className="bg-[#FAF9F6] text-xs font-semibold uppercase tracking-wide text-zinc-500">
                <tr>
                  <th className="px-4 py-3">Automation</th>
                  <th className="px-4 py-3">Trigger</th>
                  <th className="px-4 py-3">Keyword</th>
                  <th className="px-4 py-3">Created</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-zinc-100 bg-white">
                {filteredAutomations.length === 0 ? (
                  <TableEmptyRow colSpan={6}>
                    No automations match “{query}”.
                  </TableEmptyRow>
                ) : (
                  filteredAutomations.map((automation) => (
                    <tr key={automation.id}>
                      <td className="px-4 py-4 font-semibold text-zinc-900">
                        {automation.name}
                        <p className="mt-1 text-xs font-normal text-zinc-500">
                          {automation.scope}
                        </p>
                      </td>
                      <td className="px-4 py-4 text-zinc-600">
                        {automation.triggerType}
                      </td>
                      <td className="px-4 py-4 text-zinc-600">
                        {automation.keywords.join(', ') || '—'}
                      </td>
                      <td className="px-4 py-4 text-zinc-600">
                        {formatDate(automation.createdAt)}
                      </td>
                      <td className="px-4 py-4">
                        <div className="flex items-center gap-2">
                          <StatusBadge active={automation.active}>
                            {automation.active ? 'Active' : 'Paused'}
                          </StatusBadge>
                          <Toggle
                            checked={automation.active}
                            onChange={(active) =>
                              onToggle(automation.id, active)
                            }
                            label={`Set ${automation.name} ${
                              automation.active ? 'inactive' : 'active'
                            }`}
                          />
                        </div>
                      </td>
                      <td className="px-4 py-4">
                        <div className="flex items-center gap-1">
                          <button
                            type="button"
                            onClick={() => onEdit(automation)}
                            aria-label={`Edit ${automation.name}`}
                            className="rounded-lg p-2 text-zinc-500 hover:bg-zinc-100 hover:text-zinc-900"
                          >
                            <Edit3 className="h-4 w-4" />
                          </button>
                          <button
                            type="button"
                            onClick={() => onDelete(automation)}
                            aria-label={`Delete ${automation.name}`}
                            className="rounded-lg p-2 text-zinc-500 hover:bg-red-50 hover:text-red-700"
                          >
                            <Trash2 className="h-4 w-4" />
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        )}
      </Panel>
    </div>
  )
}

const emptyAutomation = {
  name: '',
  triggerType: 'Comment keyword',
  scope: 'Posts and reels',
  keywords: [],
  message: '',
  active: false,
}

export function AutomationBuilderScreen({
  automation,
  templates,
  onSave,
  onCancel,
  onCreateTemplate,
  initialMessage = '',
}) {
  const [form, setForm] = useState(() => ({
    ...emptyAutomation,
    ...(automation || {}),
    keywords: automation?.keywords || [],
    message: automation?.message || initialMessage,
  }))
  const [keywordInput, setKeywordInput] = useState(
    automation?.keywords?.join(', ') || '',
  )
  const [formError, setFormError] = useState('')

  const updateForm = (field, value) =>
    setForm((current) => ({ ...current, [field]: value }))

  const handleSubmit = (event) => {
    event.preventDefault()
    const keywords = [...new Set(
      keywordInput
        .split(',')
        .map((keyword) => keyword.trim())
        .filter(Boolean),
    )]

    if (!form.name.trim()) {
      setFormError('Add a name for this automation.')
      return
    }
    if (!keywords.length) {
      setFormError('Add at least one keyword.')
      return
    }
    if (!form.message.trim()) {
      setFormError('Add a message to send when a keyword matches.')
      return
    }

    setFormError('')
    onSave({ ...form, name: form.name.trim(), keywords })
  }

  return (
    <div className="space-y-7">
      <PageHeading
        eyebrow="Configuration"
        title={automation ? 'Edit automation' : 'Build an automation'}
        description="Set the trigger and reply. Your configuration is saved to this browser until backend automation support is available."
        action={
          <SecondaryButton onClick={onCancel}>
            <ArrowLeft className="h-4 w-4" />
            Back
          </SecondaryButton>
        }
      />

      <form onSubmit={handleSubmit} className="space-y-5">
        <Panel
          title="When should this run?"
          description="Choose which Instagram interaction should start this rule."
        >
          <div className="grid gap-5 sm:grid-cols-2">
            <FormField label="Automation name" htmlFor="automation-name">
              <input
                id="automation-name"
                required
                value={form.name}
                onChange={(event) => updateForm('name', event.target.value)}
                placeholder="e.g. Welcome new commenters"
                className={inputClassName}
              />
            </FormField>
            <FormField label="Trigger type" htmlFor="automation-trigger">
              <select
                id="automation-trigger"
                value={form.triggerType}
                onChange={(event) =>
                  updateForm('triggerType', event.target.value)
                }
                className={inputClassName}
              >
                <option>Comment keyword</option>
                <option>Story reply keyword</option>
                <option>Story mention</option>
              </select>
            </FormField>
            <FormField label="Instagram scope" htmlFor="automation-scope">
              <select
                id="automation-scope"
                value={form.scope}
                onChange={(event) => updateForm('scope', event.target.value)}
                className={inputClassName}
              >
                <option>Posts and reels</option>
                <option>Stories</option>
                <option>All content</option>
              </select>
            </FormField>
            <FormField
              label="Keywords"
              htmlFor="automation-keywords"
              hint="Separate keywords with commas."
            >
              <input
                id="automation-keywords"
                value={keywordInput}
                onChange={(event) => setKeywordInput(event.target.value)}
                placeholder="price, details, link"
                className={inputClassName}
              />
            </FormField>
          </div>
        </Panel>

        <Panel
          title="Write the reply"
          description="Choose a saved template or write a message for this automation."
          action={
            <button
              type="button"
              onClick={onCreateTemplate}
              className="inline-flex items-center gap-1.5 text-xs font-semibold text-emerald-800 hover:text-emerald-950"
            >
              <Plus className="h-3.5 w-3.5" />
              New template
            </button>
          }
        >
          {templates.length > 0 && (
            <FormField label="Use a template" htmlFor="template-choice">
              <select
                id="template-choice"
                value=""
                onChange={(event) => {
                  const selected = templates.find(
                    (template) => template.id === event.target.value,
                  )
                  if (selected) updateForm('message', selected.message)
                }}
                className={`${inputClassName} mb-4`}
              >
                <option value="">Select a saved template…</option>
                {templates.map((template) => (
                  <option key={template.id} value={template.id}>
                    {template.name}
                  </option>
                ))}
              </select>
            </FormField>
          )}
          <FormField
            label="Message template"
            htmlFor="automation-message"
            hint="Keep messages clear, conversational, and within Instagram’s messaging policies."
          >
            <textarea
              id="automation-message"
              required
              rows={5}
              maxLength={1000}
              value={form.message}
              onChange={(event) => updateForm('message', event.target.value)}
              placeholder="Hi there! Thanks for reaching out. Here’s the information you asked for…"
              className={`${inputClassName} resize-y`}
            />
            <p className="mt-1 text-right text-xs text-zinc-400">
              {form.message.length}/1000
            </p>
          </FormField>
        </Panel>

        <Panel title="Review and activate">
          <div className="flex flex-col gap-5 sm:flex-row sm:items-center sm:justify-between">
            <div>
              <p className="text-sm font-semibold text-zinc-900">
                Activate automation
              </p>
              <p className="mt-1 max-w-lg text-xs leading-5 text-zinc-500">
                Activation is a saved preference only. This workspace has no
                backend automation execution API yet.
              </p>
            </div>
            <Toggle
              checked={form.active}
              onChange={(active) => updateForm('active', active)}
              label="Activate automation"
            />
          </div>
        </Panel>

        {formError && (
          <p
            role="alert"
            className="rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800"
          >
            {formError}
          </p>
        )}
        <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <SecondaryButton onClick={onCancel}>Cancel</SecondaryButton>
          <PrimaryButton type="submit">
            <CheckCircle2 className="h-4 w-4" />
            {automation ? 'Save changes' : 'Save automation'}
          </PrimaryButton>
        </div>
      </form>
    </div>
  )
}

const inputClassName =
  'w-full rounded-xl border border-zinc-300 bg-white px-3.5 py-3 text-sm text-zinc-900 outline-none transition placeholder:text-zinc-400 focus:border-emerald-700 focus:ring-2 focus:ring-emerald-700/10'

function FormField({ label, htmlFor, hint, children }) {
  return (
    <div>
      <label
        htmlFor={htmlFor}
        className="mb-2 block text-sm font-semibold text-zinc-800"
      >
        {label}
      </label>
      {children}
      {hint && <p className="mt-1.5 text-xs text-zinc-500">{hint}</p>}
    </div>
  )
}

export function MessageTemplatesScreen({
  templates,
  onSave,
  onDelete,
  onUse,
}) {
  const [editingId, setEditingId] = useState(null)
  const [name, setName] = useState('')
  const [message, setMessage] = useState('')
  const [formError, setFormError] = useState('')

  const resetForm = () => {
    setEditingId(null)
    setName('')
    setMessage('')
    setFormError('')
  }

  const startEditing = (template) => {
    setEditingId(template.id)
    setName(template.name)
    setMessage(template.message)
    setFormError('')
  }

  const handleSubmit = (event) => {
    event.preventDefault()
    if (!name.trim() || !message.trim()) {
      setFormError('A template needs both a name and a message.')
      return
    }
    const saved = onSave({
      id: editingId,
      name: name.trim(),
      message: message.trim(),
    })
    if (saved) resetForm()
  }

  return (
    <div className="space-y-7">
      <PageHeading
        eyebrow="Reusable replies"
        title="Message templates"
        description="Write your replies once, then reuse them in any automation."
      />

      <Panel
        title={editingId ? 'Edit template' : 'Create a template'}
        description="Templates are saved in this browser and scoped to your account."
      >
        <form onSubmit={handleSubmit} className="space-y-4">
          <div className="grid gap-4 sm:grid-cols-2">
            <FormField label="Template name" htmlFor="template-name">
              <input
                id="template-name"
                required
                value={name}
                onChange={(event) => setName(event.target.value)}
                placeholder="e.g. Product details"
                className={inputClassName}
              />
            </FormField>
            <FormField label="Message" htmlFor="template-message">
              <textarea
                id="template-message"
                required
                rows={3}
                maxLength={1000}
                value={message}
                onChange={(event) => setMessage(event.target.value)}
                placeholder="Write the message you want to reuse…"
                className={`${inputClassName} resize-y`}
              />
            </FormField>
          </div>
          {formError && (
            <p role="alert" className="text-sm text-red-700">
              {formError}
            </p>
          )}
          <div className="flex flex-wrap gap-2">
            <PrimaryButton type="submit">
              <CheckCircle2 className="h-4 w-4" />
              {editingId ? 'Save template' : 'Add template'}
            </PrimaryButton>
            {editingId && (
              <SecondaryButton onClick={resetForm}>Cancel edit</SecondaryButton>
            )}
          </div>
        </form>
      </Panel>

      {templates.length ? (
        <div className="grid gap-4 lg:grid-cols-2">
          {templates.map((template) => (
            <Panel
              key={template.id}
              title={template.name}
            >
              <p className="min-h-16 whitespace-pre-wrap text-sm leading-6 text-zinc-600">
                {template.message}
              </p>
              <div className="mt-4 flex flex-wrap gap-2 border-t border-zinc-100 pt-4">
                <SecondaryButton
                  onClick={() => onUse(template)}
                  className="!py-2 text-xs"
                >
                  Use in automation
                </SecondaryButton>
                <button
                  type="button"
                  onClick={() => startEditing(template)}
                  className="rounded-full px-3 py-2 text-xs font-semibold text-zinc-600 hover:bg-zinc-100"
                >
                  Edit
                </button>
                <button
                  type="button"
                  onClick={() => onDelete(template)}
                  aria-label={`Delete ${template.name}`}
                  className="rounded-full p-2 text-zinc-400 hover:bg-red-50 hover:text-red-700"
                >
                  <Trash2 className="h-3.5 w-3.5" />
                </button>
              </div>
            </Panel>
          ))}
        </div>
      ) : (
        <EmptyState
          title="No message templates yet"
          description="Create a reusable reply here, or save your first message while building an automation."
          icon={FileText}
        />
      )}
    </div>
  )
}

export function ActivityLogsScreen({
  deliveries,
  totalElements,
  page,
  totalPages,
  search,
  status,
  accountId,
  accounts,
  isLoading,
  error,
  onSearchChange,
  onStatusChange,
  onAccountChange,
  onPageChange,
  onRetry,
}) {
  return (
    <div className="space-y-7">
      <PageHeading
        eyebrow="Delivery history"
        title="Activity logs"
        description="Search and filter the paginated delivery records from your workspace."
      />
      <Panel
        title={`${totalElements} delivery records`}
        description="Use filters to find deliveries by status, connected account, or comment text."
      >
        <div className="mb-5 grid gap-3 md:grid-cols-[minmax(220px,1fr)_180px_220px]">
          <label
            htmlFor="delivery-search"
            className="flex items-center gap-2 rounded-xl border border-zinc-200 bg-white px-3.5 py-2.5 text-sm text-zinc-500 focus-within:border-emerald-700"
          >
            <Search className="h-4 w-4" />
            <input
              id="delivery-search"
              type="search"
              maxLength={100}
              value={search}
              onChange={(event) => onSearchChange(event.target.value)}
              placeholder="Search comments or usernames"
              className="w-full bg-transparent text-sm text-zinc-900 outline-none placeholder:text-zinc-400"
            />
          </label>
          <label className="sr-only" htmlFor="delivery-status">
            Filter by delivery status
          </label>
          <select
            id="delivery-status"
            value={status}
            onChange={(event) => onStatusChange(event.target.value)}
            className="rounded-xl border border-zinc-200 bg-white px-3.5 py-2.5 text-sm text-zinc-700 outline-none focus:border-emerald-700"
          >
            <option value="">All statuses</option>
            {['PENDING', 'PROCESSING', 'SENT', 'FAILED', 'SKIPPED', 'UNKNOWN'].map(
              (deliveryStatus) => (
                <option key={deliveryStatus} value={deliveryStatus}>
                  {deliveryStatus}
                </option>
              ),
            )}
          </select>
          <label className="sr-only" htmlFor="delivery-account">
            Filter by Instagram account
          </label>
          <select
            id="delivery-account"
            value={accountId}
            onChange={(event) => onAccountChange(event.target.value)}
            className="rounded-xl border border-zinc-200 bg-white px-3.5 py-2.5 text-sm text-zinc-700 outline-none focus:border-emerald-700"
          >
            <option value="">All Instagram accounts</option>
            {accounts.map((account) => (
              <option key={account.id} value={account.id}>
                @{account.username}
              </option>
            ))}
          </select>
        </div>

        {error ? (
          <div
            role="alert"
            className="rounded-xl border border-red-200 bg-red-50 px-4 py-4 text-sm text-red-800"
          >
            <p>{error}</p>
            <button
              type="button"
              onClick={onRetry}
              className="mt-3 font-semibold underline underline-offset-4"
            >
              Try again
            </button>
          </div>
        ) : isLoading ? (
          <div role="status" className="space-y-3 py-5">
            <p className="text-sm text-zinc-500">Loading delivery history…</p>
            <div className="h-12 animate-pulse rounded-xl bg-zinc-100" />
            <div className="h-12 animate-pulse rounded-xl bg-zinc-100" />
          </div>
        ) : deliveries.length === 0 ? (
          <EmptyState
            title="No matching deliveries"
            description="No records match the selected filters. Try clearing the search or status filter."
            icon={Activity}
          />
        ) : (
          <div className="overflow-x-auto rounded-xl border border-zinc-200">
            <table className="w-full min-w-[900px] text-left text-sm">
              <thead className="bg-[#FAF9F6] text-xs font-semibold uppercase tracking-wide text-zinc-500">
                <tr>
                  <th className="px-4 py-3">Automation</th>
                  <th className="px-4 py-3">Instagram account</th>
                  <th className="px-4 py-3">Commenter</th>
                  <th className="px-4 py-3">Comment</th>
                  <th className="px-4 py-3">Delivery</th>
                  <th className="px-4 py-3">Updated</th>
                  <th className="px-4 py-3">Error</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-zinc-100 bg-white">
                {deliveries.map((entry) => (
                  <tr key={entry.id}>
                    <td className="px-4 py-4 text-zinc-700">
                      {entry.automationRuleName || 'Private reply'}
                    </td>
                    <td className="px-4 py-4 text-zinc-600">
                      @{entry.instagramUsername || '—'}
                    </td>
                    <td className="px-4 py-4 text-zinc-600">
                      {entry.commenterUsername
                        ? `@${entry.commenterUsername}`
                        : '—'}
                    </td>
                    <td className="px-4 py-4 text-zinc-600">
                      {entry.commentText || '—'}
                    </td>
                    <td className="px-4 py-4">
                      <StatusBadge active={entry.status === 'SENT'}>
                        {entry.status}
                      </StatusBadge>
                    </td>
                    <td className="px-4 py-4 text-zinc-600">
                      {formatDate(entry.updatedAt || entry.createdAt)}
                    </td>
                    <td className="px-4 py-4 text-zinc-500">
                      {entry.errorCode || '—'}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        {!error && (
          <div className="mt-5 flex flex-wrap items-center justify-between gap-3">
            <p className="text-xs text-zinc-500">
              Showing {deliveries.length} of {totalElements}
            </p>
            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={() => onPageChange(page - 1)}
                disabled={isLoading || page <= 0}
                className="rounded-full border border-zinc-300 bg-white px-3.5 py-2 text-xs font-semibold text-zinc-700 transition hover:bg-zinc-50 disabled:cursor-not-allowed disabled:opacity-50"
              >
                Previous
              </button>
              <span className="min-w-20 text-center text-xs text-zinc-500">
                Page {totalPages > 0 ? page + 1 : 0} of {totalPages}
              </span>
              <button
                type="button"
                onClick={() => onPageChange(page + 1)}
                disabled={isLoading || page + 1 >= totalPages}
                className="rounded-full border border-zinc-300 bg-white px-3.5 py-2 text-xs font-semibold text-zinc-700 transition hover:bg-zinc-50 disabled:cursor-not-allowed disabled:opacity-50"
              >
                Next
              </button>
            </div>
          </div>
        )}
      </Panel>
      <p className="flex items-start gap-2 text-xs leading-5 text-zinc-500">
        <ShieldCheck className="mt-0.5 h-4 w-4 shrink-0 text-emerald-700" />
        Delivery history is loaded from the backend's paginated
        <code className="rounded bg-white px-1">/api/deliveries</code> endpoint.
        Full raw webhook event history is not included in this response.
      </p>
    </div>
  )
}

export function DashboardLoading() {
  return (
    <div aria-label="Loading dashboard" className="animate-pulse space-y-5">
      <div className="h-24 rounded-2xl bg-zinc-200/60" />
      <div className="grid gap-4 sm:grid-cols-3">
        <div className="h-36 rounded-2xl bg-zinc-200/60" />
        <div className="h-36 rounded-2xl bg-zinc-200/60" />
        <div className="h-36 rounded-2xl bg-zinc-200/60" />
      </div>
      <div className="h-64 rounded-2xl bg-zinc-200/60" />
    </div>
  )
}
