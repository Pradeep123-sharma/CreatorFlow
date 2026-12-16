import { useEffect, useState } from 'react'
import { getAdminCompliance } from '../services/adminService'
import { formatDate, statusTone } from '../adminUtils'
import { EmptyState, ErrorState, LoadingState, Modal, PageHeader, Pagination, StatusBadge } from '../components/AdminPrimitives'

export function AdminCompliance() {
  const [type, setType] = useState('ALL')
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [data, setData] = useState({ content: [], totalElements: 0, totalPages: 0 })
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [revision, setRevision] = useState(0)
  const [selected, setSelected] = useState(null)
  useEffect(() => {
    let active = true
    getAdminCompliance({ type, page, size }).then((result) => { if (active) setData(result) }).catch((requestError) => { if (active) setError(requestError.message) }).finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [type, page, size, revision])
  return (
    <div className="space-y-5">
      <PageHeader title="Meta Compliance" description="Review Meta deauthorization and data deletion requests." />
      <section className="rounded-xl border border-zinc-200 bg-white shadow-sm">
        <div className="border-b border-zinc-200 p-4"><select aria-label="Request type" value={type} onChange={(event) => { setType(event.target.value); setPage(0); setLoading(true); setError('') }} className="h-10 w-full max-w-xs rounded-lg border border-zinc-200 px-3 text-sm"><option>ALL</option><option>DEAUTHORIZE</option><option>DATA_DELETION</option></select></div>
        {loading ? <LoadingState /> : error ? <div className="p-4"><ErrorState message={error} onRetry={() => setRevision((value) => value + 1)} /></div> : (
          <><div className="overflow-x-auto"><table className="w-full min-w-[950px] text-left"><thead className="border-b border-zinc-200 bg-zinc-50/70 text-[11px] uppercase tracking-wide text-zinc-500"><tr>{['Request ID','Type','Meta User ID','Confirmation','Status','Accounts','Details','Requested','Completed'].map((label) => <th key={label} className="px-4 py-3 font-bold">{label}</th>)}</tr></thead><tbody className="divide-y divide-zinc-100">{data.content.length === 0 ? <tr><td colSpan="9"><EmptyState /></td></tr> : data.content.map((request) => <tr key={request.id} className="text-sm text-zinc-700 hover:bg-zinc-50/60"><td className="px-4 py-3 font-mono text-xs">#{request.id}</td><td className="px-4 py-3"><StatusBadge tone="info">{request.requestType}</StatusBadge></td><td className="px-4 py-3 font-mono text-xs">{request.metaUserId}</td><td className="max-w-32 truncate px-4 py-3 font-mono text-xs">{request.confirmationCode || '—'}</td><td className="px-4 py-3"><StatusBadge tone={statusTone(request.status)}>{request.status}</StatusBadge></td><td className="px-4 py-3">{request.accountsAffected}</td><td className="px-4 py-3"><button type="button" onClick={() => setSelected(request)} className="text-xs font-bold text-emerald-800 underline-offset-2 hover:underline">View details</button></td><td className="whitespace-nowrap px-4 py-3 text-xs">{formatDate(request.requestedAt)}</td><td className="whitespace-nowrap px-4 py-3 text-xs">{formatDate(request.completedAt)}</td></tr>)}</tbody></table></div><Pagination page={data.page} size={data.size || size} totalElements={data.totalElements} totalPages={data.totalPages} onPage={setPage} onSize={(value) => { setSize(value); setPage(0) }} /></>
        )}
      </section>
      <Modal open={Boolean(selected)} title={`Compliance request #${selected?.id || ''}`} onClose={() => setSelected(null)}><dl className="grid grid-cols-[140px_1fr] gap-x-4 gap-y-3 text-sm"><dt className="text-zinc-500">Type</dt><dd>{selected?.requestType}</dd><dt className="text-zinc-500">Meta user ID</dt><dd className="break-all font-mono text-xs">{selected?.metaUserId}</dd><dt className="text-zinc-500">Status</dt><dd><StatusBadge tone={statusTone(selected?.status)}>{selected?.status}</StatusBadge></dd><dt className="text-zinc-500">Accounts affected</dt><dd>{selected?.accountsAffected}</dd><dt className="text-zinc-500">Details</dt><dd className="whitespace-pre-wrap break-words text-zinc-700">{selected?.details || 'No details supplied.'}</dd></dl></Modal>
    </div>
  )
}
