import { useEffect, useState } from 'react'
import { Search } from 'lucide-react'
import { getAdminWebhooks, retryAdminWebhook } from '../services/adminService'
import { formatDate, statusTone } from '../adminUtils'
import { EmptyState, ErrorState, LoadingState, Modal, PageHeader, Pagination, StatusBadge, Toast } from '../components/AdminPrimitives'

const statuses = ['ALL','PENDING','PROCESSING','PROCESSED','FAILED','SKIPPED']

export function AdminWebhooks() {
  const [search, setSearch] = useState('')
  const [debouncedSearch, setDebouncedSearch] = useState('')
  const [status, setStatus] = useState('ALL')
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [data, setData] = useState({ content: [], totalElements: 0, totalPages: 0 })
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [revision, setRevision] = useState(0)
  const [selected, setSelected] = useState(null)
  const [submitting, setSubmitting] = useState(false)
  const [toast, setToast] = useState(null)
  useEffect(() => { const timer = setTimeout(() => setDebouncedSearch(search), 350); return () => clearTimeout(timer) }, [search])
  useEffect(() => {
    let active = true
    getAdminWebhooks({ search: debouncedSearch, status, page, size }).then((result) => { if (active) setData(result) }).catch((requestError) => { if (active) setError(requestError.message) }).finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [debouncedSearch, status, page, size, revision])
  const retry = async () => {
    if (!selected) return
    setSubmitting(true)
    try {
      const result = await retryAdminWebhook(selected.id)
      setToast({ type: 'success', message: result.message || 'Webhook event queued for retry' })
      setSelected(null)
      setRevision((value) => value + 1)
    } catch (requestError) { setToast({ type: 'error', message: requestError.message }) }
    finally { setSubmitting(false) }
  }
  return (
    <div className="space-y-5">
      <PageHeader title="Webhook Events" description="Inspect incoming Meta events and retry failed deliveries." />
      <section className="rounded-xl border border-zinc-200 bg-white shadow-sm"><div className="grid gap-3 border-b border-zinc-200 p-4 sm:grid-cols-[1fr_220px]"><label className="relative"><Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-zinc-400" /><input value={search} onChange={(event) => { setSearch(event.target.value); setPage(0); setLoading(true); setError('') }} placeholder="Search owner or commenter" className="h-10 w-full rounded-lg border border-zinc-200 pl-9 pr-3 text-sm outline-none focus:border-emerald-600" /></label><select value={status} onChange={(event) => { setStatus(event.target.value); setPage(0); setLoading(true); setError('') }} className="h-10 rounded-lg border border-zinc-200 px-3 text-sm">{statuses.map((item) => <option key={item}>{item}</option>)}</select></div>
        {loading ? <LoadingState /> : error ? <div className="p-4"><ErrorState message={error} onRetry={() => setRevision((value) => value + 1)} /></div> : (
          <><div className="overflow-x-auto"><table className="w-full min-w-[1250px] text-left"><thead className="border-b border-zinc-200 bg-zinc-50/70 text-[11px] uppercase tracking-wide text-zinc-500"><tr>{['Event ID','Owner','Instagram','Commenter','Comment','Media','Status','Retries','Error','Next attempt','Processed','Created','Action'].map((label) => <th key={label} className="px-4 py-3 font-bold">{label}</th>)}</tr></thead><tbody className="divide-y divide-zinc-100">{data.content.length === 0 ? <tr><td colSpan="13"><EmptyState /></td></tr> : data.content.map((event) => <tr key={event.id} className="text-sm text-zinc-700 hover:bg-zinc-50/60"><td className="px-4 py-3 font-mono text-xs">#{event.id}</td><td className="px-4 py-3 font-semibold text-zinc-900">{event.ownerEmail}</td><td className="px-4 py-3">@{event.instagramUsername}</td><td className="px-4 py-3">{event.commenterUsername || '—'}</td><td className="max-w-40 truncate px-4 py-3">{event.commentText || '—'}</td><td className="max-w-32 truncate px-4 py-3 font-mono text-xs">{event.mediaId || '—'}</td><td className="px-4 py-3"><StatusBadge tone={statusTone(event.status)}>{event.status}</StatusBadge></td><td className="px-4 py-3">{event.retryCount}</td><td className="max-w-32 px-4 py-3 text-xs text-red-700">{event.lastErrorCode || '—'}</td><td className="whitespace-nowrap px-4 py-3 text-xs">{formatDate(event.nextAttemptAt)}</td><td className="whitespace-nowrap px-4 py-3 text-xs">{formatDate(event.processedAt)}</td><td className="whitespace-nowrap px-4 py-3 text-xs">{formatDate(event.createdAt)}</td><td className="px-4 py-3">{event.status === 'FAILED' && <button type="button" onClick={() => setSelected(event)} className="rounded-lg border border-zinc-200 px-3 py-1.5 text-xs font-bold text-zinc-700 hover:border-emerald-300 hover:text-emerald-800">Retry</button>}</td></tr>)}</tbody></table></div><Pagination page={data.page} size={data.size || size} totalElements={data.totalElements} totalPages={data.totalPages} onPage={setPage} onSize={(value) => { setSize(value); setPage(0) }} /></>
        )}
      </section>
      <Modal open={Boolean(selected)} title={`Retry webhook #${selected?.id || ''}`} onClose={() => !submitting && setSelected(null)} footer={<><button type="button" disabled={submitting} onClick={() => setSelected(null)} className="rounded-lg border border-zinc-200 px-4 py-2 text-sm font-semibold">Cancel</button><button type="button" disabled={submitting} onClick={retry} className="rounded-lg bg-zinc-900 px-4 py-2 text-sm font-semibold text-white">{submitting ? 'Queuing…' : 'Confirm retry'}</button></>}><p className="text-sm leading-6 text-zinc-600">This will queue the failed webhook event for another processing attempt.</p></Modal>
      <Toast toast={toast} onClose={() => setToast(null)} />
    </div>
  )
}
