import { useEffect, useState } from 'react'
import { RefreshCw, Users, ShieldCheck, Camera, Zap, Send, ClipboardCheck } from 'lucide-react'
import { getAdminOverview } from '../services/adminService'
import { ErrorState, LoadingState, PageHeader, StatusBadge } from '../components/AdminPrimitives'

function StatCard({ label, value, icon: Icon, accent = false }) {
  return (
    <article className="rounded-2xl border border-zinc-200/80 bg-white/80 p-5 shadow-sm">
      <div className="flex items-start justify-between">
        <div>
          <p className="text-xs font-medium text-zinc-500">{label}</p>
          <p className="mt-3 text-3xl font-semibold tracking-tight text-zinc-950">{value ?? '—'}</p>
        </div>
        <span className={`flex h-10 w-10 items-center justify-center rounded-xl ${accent ? 'bg-emerald-100 text-emerald-800' : 'bg-zinc-100 text-zinc-600'}`}><Icon className="h-5 w-5" /></span>
      </div>
    </article>
  )
}

export function AdminOverview() {
  const [data, setData] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [revision, setRevision] = useState(0)

  useEffect(() => {
    let active = true
    getAdminOverview()
      .then((result) => { if (active) setData(result) })
      .catch((requestError) => { if (active) setError(requestError.message) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [revision])

  return (
    <div className="space-y-7">
      <PageHeader title="Overview" description={data?.currentMonth ? `Platform summary for ${data.currentMonth}` : 'Real-time platform administration summary'} action={
        <button type="button" onClick={() => { setLoading(true); setError(''); setRevision((value) => value + 1) }} disabled={loading} className="inline-flex items-center gap-2 rounded-full border border-zinc-300 bg-white/70 px-4 py-2.5 text-sm font-semibold text-zinc-700 shadow-sm transition hover:bg-white disabled:opacity-50"><RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />Refresh</button>
      } />
      {loading && <LoadingState />}
      {!loading && error && <ErrorState message={error} onRetry={() => setRevision((value) => value + 1)} />}
      {!loading && data && (
        <>
          <section className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
            <StatCard label="Total users" value={data.totalUsers} icon={Users} accent />
            <StatCard label="Verified users" value={data.verifiedUsers} icon={ShieldCheck} />
            <StatCard label="Suspended users" value={data.suspendedUsers} icon={Users} />
            <StatCard label="Admin users" value={data.adminUsers} icon={ShieldCheck} />
            <StatCard label="Instagram accounts" value={data.totalInstagramAccounts} icon={Camera} accent />
            <StatCard label="Expiring soon" value={data.expiringSoonAccounts} icon={Camera} />
            <StatCard label="Refresh errors" value={data.tokenRefreshErrorAccounts} icon={Camera} />
            <StatCard label="Automation rules" value={data.totalAutomationRules} icon={Zap} />
            <StatCard label="Active rules" value={data.activeAutomationRules} icon={Zap} accent />
            <StatCard label="Current month sent DMs" value={data.currentMonthSentDms} icon={Send} />
            <StatCard label="Compliance requests" value={data.totalComplianceRequests} icon={ClipboardCheck} />
          </section>
          <section className="grid gap-4 lg:grid-cols-2">
            <StatusDistribution title="Deliveries by status" values={data.deliveriesByStatus} />
            <StatusDistribution title="Webhooks by status" values={data.webhooksByStatus} />
          </section>
        </>
      )}
    </div>
  )
}

function StatusDistribution({ title, values }) {
  const entries = Object.entries(values || {}).filter(([, value]) => value !== null)
  const total = entries.reduce((sum, [, value]) => sum + Number(value || 0), 0)
  return (
    <article className="rounded-2xl border border-zinc-200/80 bg-white/80 p-5 shadow-sm">
      <div className="flex items-center justify-between"><h2 className="text-sm font-bold text-zinc-900">{title}</h2><StatusBadge tone="neutral">{total} total</StatusBadge></div>
      {entries.length === 0 ? <p className="mt-8 text-center text-sm text-zinc-500">No data available</p> : (
        <div className="mt-5 space-y-3">
          {entries.map(([status, value]) => {
            const count = Number(value || 0)
            const percent = total ? Math.round((count / total) * 100) : 0
            return (
              <div key={status}>
                <div className="mb-1.5 flex justify-between text-xs"><span className="font-semibold text-zinc-700">{status}</span><span className="text-zinc-500">{count} ({percent}%)</span></div>
                <div className="h-2 overflow-hidden rounded-full bg-zinc-100"><div className="h-full rounded-full bg-emerald-600" style={{ width: `${percent}%` }} /></div>
              </div>
            )
          })}
        </div>
      )}
    </article>
  )
}
