import { useEffect, useState } from 'react'
import { Search } from 'lucide-react'
import { getAdminDeliveries } from '../services/adminService'
import { formatDate, statusTone } from '../adminUtils'
import { EmptyState, ErrorState, LoadingState, Modal, PageHeader, Pagination, StatusBadge } from '../components/AdminPrimitives'

const statuses = ['ALL','PENDING','PROCESSING','AWAITING_FOLLOW','SENT','FAILED','SKIPPED','UNKNOWN']

export function AdminDeliveries() {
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
  useEffect(() => { const timer = setTimeout(() => setDebouncedSearch(search), 350); return () => clearTimeout(timer) }, [search])
  useEffect(() => {
    let active = true
    getAdminDeliveries({ search: debouncedSearch, status, page, size }).then((result) => { if (active) setData(result) }).catch((requestError) => { if (active) setError(requestError.message) }).finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [debouncedSearch, status, page, size, revision])
  return (
    <div className="space-y-5">
      <PageHeader title="DM Deliveries" description="Monitor automated message attempts and delivery failures." />
      <section className="rounded-xl border border-zinc-200 bg-white shadow-sm">
        <div className="grid gap-3 border-b border-zinc-200 p-4 sm:grid-cols-[1fr_220px]"><label className="relative"><Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-zinc-400" /><input value={search} onChange={(event) => { setSearch(event.target.value); setPage(0); setLoading(true); setError('') }} placeholder="Search owner or username" className="h-10 w-full rounded-lg border border-zinc-200 pl-9 pr-3 text-sm outline-none focus:border-emerald-600" /></label><select value={status} onChange={(event) => { setStatus(event.target.value); setPage(0); setLoading(true); setError('') }} className="h-10 rounded-lg border border-zinc-200 px-3 text-sm">{statuses.map((item) => <option key={item}>{item}</option>)}</select></div>
        {loading ? <LoadingState /> : error ? <div className="p-4"><ErrorState message={error} onRetry={() => setRevision((value) => value + 1)} /></div> : (
          <>
            <div className="overflow-x-auto"><table className="w-full min-w-[1150px] text-left"><thead className="border-b border-zinc-200 bg-zinc-50/70 text-[11px] uppercase tracking-wide text-zinc-500"><tr>{['Delivery ID','Owner','Instagram','Automation','Comment','Commenter','Status','Attempts','Error','Sent','Created'].map((label) => <th key={label} className="px-4 py-3 font-bold">{label}</th>)}</tr></thead>
              <tbody className="divide-y divide-zinc-100">{data.content.length === 0 ? <tr><td colSpan="11"><EmptyState /></td></tr> : data.content.map((delivery) => <tr key={delivery.id} className="text-sm text-zinc-700 hover:bg-zinc-50/60"><td className="px-4 py-3 font-mono text-xs">#{delivery.id}</td><td className="px-4 py-3 font-semibold text-zinc-900">{delivery.ownerEmail}</td><td className="px-4 py-3">@{delivery.instagramUsername}</td><td className="px-4 py-3">{delivery.automationRuleName || '—'}</td><td className="max-w-32 truncate px-4 py-3 font-mono text-xs">{delivery.commentId || '—'}</td><td className="px-4 py-3">{delivery.commenterUsername || '—'}</td><td className="px-4 py-3"><button type="button" onClick={() => setSelected(delivery)}><StatusBadge tone={statusTone(delivery.status)}>{delivery.status}</StatusBadge></button></td><td className="px-4 py-3">{delivery.attemptCount}</td><td className="max-w-32 px-4 py-3 text-xs text-red-700">{delivery.errorCode || '—'}</td><td className="whitespace-nowrap px-4 py-3 text-xs">{formatDate(delivery.sentAt)}</td><td className="whitespace-nowrap px-4 py-3 text-xs">{formatDate(delivery.createdAt)}</td></tr>)}</tbody></table></div>
            <Pagination page={data.page} size={data.size || size} totalElements={data.totalElements} totalPages={data.totalPages} onPage={setPage} onSize={(value) => { setSize(value); setPage(0) }} />
          </>
        )}
      </section>
      <Modal open={Boolean(selected)} title={`Delivery #${selected?.id || ''}`} onClose={() => setSelected(null)}><dl className="grid grid-cols-[140px_1fr] gap-x-4 gap-y-3 text-sm"><dt className="text-zinc-500">Status</dt><dd><StatusBadge tone={statusTone(selected?.status)}>{selected?.status || '—'}</StatusBadge></dd><dt className="text-zinc-500">Error code</dt><dd className="break-all text-red-700">{selected?.errorCode || 'None'}</dd><dt className="text-zinc-500">Comment ID</dt><dd className="break-all font-mono text-xs">{selected?.commentId || '—'}</dd><dt className="text-zinc-500">Automation</dt><dd>{selected?.automationRuleName || '—'}</dd></dl></Modal>
    </div>
  )
}
