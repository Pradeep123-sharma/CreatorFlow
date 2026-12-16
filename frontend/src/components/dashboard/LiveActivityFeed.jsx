import { useEffect, useMemo, useState } from 'react'
import {
  Activity,
  CheckCircle2,
  LoaderCircle,
  Radio,
  RefreshCw,
  TriangleAlert,
} from 'lucide-react'
import { getCurrentUser } from '../../services/authService'
import { fetchActivityFeed, getActivityStreamUrl } from '../../services/activityService'
import { ApiError } from '../../services/http'
import { EmptyState, Panel } from './DashboardPrimitives'

function relativeTime(value) {
  if (!value) return 'Just now'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return 'Unknown time'
  const seconds = Math.max(0, Math.floor((Date.now() - date.getTime()) / 1000))
  if (seconds < 60) return `${seconds}s ago`
  const minutes = Math.floor(seconds / 60)
  if (minutes < 60) return `${minutes}m ago`
  const hours = Math.floor(minutes / 60)
  if (hours < 24) return `${hours}h ago`
  return `${Math.floor(hours / 24)}d ago`
}

function describeEvent(activity) {
  const eventType = String(activity.eventType || '').replaceAll('_', ' ').toLowerCase()
  const label = eventType
    ? eventType.charAt(0).toUpperCase() + eventType.slice(1)
    : 'Instagram activity'
  return activity.commenterUsername
    ? `@${activity.commenterUsername} · ${label}`
    : label
}

function mergeActivities(current, incoming) {
  const byId = new Map()
  for (const activity of [...incoming, ...current]) {
    if (activity?.id != null && !byId.has(activity.id)) byId.set(activity.id, activity)
  }
  return [...byId.values()].sort((left, right) => Number(right.id) - Number(left.id))
}

export function LiveActivityFeed({
  expanded = false,
  className = '',
  onUsageUpdate,
  onActivity,
}) {
  const [activities, setActivities] = useState([])
  const [isLoading, setIsLoading] = useState(true)
  const [error, setError] = useState('')
  const [connection, setConnection] = useState('connecting')
  const [retryKey, setRetryKey] = useState(0)

  useEffect(() => {
    let cancelled = false
    let eventSource
    let authCheckInProgress = false

    const streamUrl = getActivityStreamUrl({ limit: expanded ? 100 : 10 })

    async function loadHistory() {
      setIsLoading(true)
      setError('')
      try {
        const result = await fetchActivityFeed({ limit: expanded ? 100 : 10 })
        if (cancelled) return
        setActivities((current) => mergeActivities(current, result.items || []))
        for (const activity of result.items || []) {
          if (activity.eventType === 'DM_SENT') onActivity?.(activity)
        }
        if (result.currentMonth) {
          onUsageUpdate?.({
            currentMonth: result.currentMonth,
            monthlyDmCount: result.monthlyDmCount,
            monthlyDmUsageByAccount: result.monthlyDmUsageByAccount || [],
          })
        }
      } catch (loadError) {
        if (!cancelled) setError(loadError.message)
      } finally {
        if (!cancelled) setIsLoading(false)
      }
    }

    const openStream = () => {
      eventSource = new EventSource(streamUrl)
      eventSource.onopen = () => {
        if (cancelled) return
        setConnection('connected')
        setError('')
      }
      eventSource.addEventListener('snapshot', (event) => {
        if (cancelled) return
        try {
          const snapshot = JSON.parse(event.data)
          setActivities((current) => mergeActivities(current, snapshot.items || []))
          for (const activity of snapshot.items || []) {
            if (activity.eventType === 'DM_SENT') onActivity?.(activity)
          }
          if (snapshot.currentMonth) {
            onUsageUpdate?.({
              currentMonth: snapshot.currentMonth,
              monthlyDmCount: snapshot.monthlyDmCount,
              monthlyDmUsageByAccount: snapshot.monthlyDmUsageByAccount || [],
            })
          }
          setConnection('connected')
        } catch {
          setError('The activity stream returned unreadable data.')
        }
      })
      eventSource.addEventListener('activity', (event) => {
        if (cancelled) return
        try {
          const activity = JSON.parse(event.data)
          setActivities((current) => mergeActivities(current, [activity]))
          if (activity.eventType === 'DM_SENT') onActivity?.(activity)
        } catch {
          setError('An activity update could not be read.')
        }
      })
      eventSource.addEventListener('usage', (event) => {
        if (cancelled) return
        try {
          onUsageUpdate?.(JSON.parse(event.data))
        } catch {
          setError('A monthly usage update could not be read.')
        }
      })
      eventSource.onerror = async () => {
        if (cancelled) return
        setConnection('reconnecting')
        if (authCheckInProgress) return
        authCheckInProgress = true
        try {
          await getCurrentUser()
        } catch (authError) {
          if (authError instanceof ApiError && authError.status === 401) {
            eventSource?.close()
            setConnection('expired')
            setError('Your session expired. Sign in again to view activity.')
          } else {
            setError(authError.message)
          }
        } finally {
          authCheckInProgress = false
        }
      }
    }

    loadHistory()
    openStream()
    return () => {
      cancelled = true
      eventSource?.close()
    }
  }, [expanded, onActivity, onUsageUpdate, retryKey])

  const connectionLabel = useMemo(() => {
    if (connection === 'connected') return 'Live'
    if (connection === 'expired') return 'Session expired'
    if (connection === 'reconnecting') return 'Reconnecting'
    return 'Connecting'
  }, [connection])

  const shownActivities = expanded ? activities : activities.slice(0, 5)

  return (
    <Panel
      title={expanded ? 'Activity history' : 'Recent activity'}
      description={expanded
        ? 'Latest events from your authenticated Instagram workspace.'
        : 'The latest events from your Instagram workspace.'}
      action={
        <span className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-[10px] font-semibold ${
          connection === 'connected'
            ? 'bg-emerald-50 text-emerald-800'
            : connection === 'expired'
              ? 'bg-red-50 text-red-700'
              : 'bg-amber-50 text-amber-800'
        }`}>
          {connection === 'connected'
            ? <Radio className="h-3 w-3" />
            : <LoaderCircle className="h-3 w-3 animate-spin" />}
          {connectionLabel}
        </span>
      }
      className={className}
    >
      {error && (
        <div role="alert" className="mb-3 flex items-center justify-between gap-3 rounded-xl border border-red-200 bg-red-50 px-3 py-2.5 text-xs text-red-800">
          <span className="min-w-0 break-words">{error}</span>
          {connection !== 'expired' && (
            <button
              type="button"
              onClick={() => setRetryKey((key) => key + 1)}
              className="inline-flex shrink-0 items-center gap-1 font-semibold underline underline-offset-4"
            >
              <RefreshCw className="h-3 w-3" />
              Retry
            </button>
          )}
        </div>
      )}
      {isLoading ? (
        <div role="status" className="space-y-3">
          {[0, 1, 2].map((item) => (
            <div key={item} className="h-14 animate-pulse rounded-xl bg-zinc-100" />
          ))}
        </div>
      ) : shownActivities.length === 0 ? (
        <EmptyState
          title="No activity yet"
          description="New Instagram automation events will appear here as they happen."
          icon={Activity}
        />
      ) : (
        <ul className="divide-y divide-zinc-100">
          {shownActivities.map((activity) => (
            <li key={activity.id} className="flex items-start gap-3 py-3 first:pt-0">
              <span className={`mt-0.5 flex h-8 w-8 shrink-0 items-center justify-center rounded-full ${
                activity.eventType === 'DM_SENT'
                  ? 'bg-emerald-100 text-emerald-800'
                  : 'bg-zinc-100 text-zinc-600'
              }`}>
                {activity.eventType === 'DM_SENT'
                  ? <CheckCircle2 className="h-4 w-4" />
                  : <TriangleAlert className="h-4 w-4" />}
              </span>
              <div className="min-w-0 flex-1">
                <p className="break-words text-sm font-semibold text-zinc-900">
                  {describeEvent(activity)}
                </p>
                {(activity.ruleName || activity.instagramUsername) && (
                  <p className="mt-0.5 truncate text-xs text-zinc-500">
                    {activity.ruleName || `@${activity.instagramUsername}`}
                  </p>
                )}
                {activity.commentText && (
                  <p className="mt-1 break-words text-xs leading-5 text-zinc-600">
                    “{activity.commentText}”
                  </p>
                )}
                {activity.details && (
                  <p className="mt-1 break-words text-xs leading-5 text-zinc-500">
                    {activity.details}
                  </p>
                )}
                <p className="mt-1 text-[11px] text-zinc-400">
                  {relativeTime(activity.createdAt)}
                </p>
              </div>
            </li>
          ))}
        </ul>
      )}
    </Panel>
  )
}
