import { useEffect, useState } from 'react'
import { getAdminAuditLogs } from '../services/adminService'
import { formatDate } from '../adminUtils'
import { EmptyState, ErrorState, LoadingState, Modal, PageHeader, Pagination, StatusBadge } from '../components/AdminPrimitives'

function readableAction(action) {
  if (!action) return 'Unknown action'
  return action.split('_').map((word) => word.charAt(0) + word.slice(1).toLowerCase()).join(' ')
}

export function AdminAuditLogs() {
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [data, setData] = useState({ content: [], totalElements: 0, totalPages: 0 })
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [revision, setRevision] = useState(0)
  const [selected, setSelected] = useState(null)
  useEffect(() => {
    let active = true
    getAdminAuditLogs({ page, size }).then((result) => { if (active) setData(result) }).catch((requestError) => { if (active) setError(requestError.message) }).finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [page, size, revision])
  return (
    <div className="space-y-5">
      <PageHeader title="Audit Logs" description="Read-only record of administrator actions." />
      <section className="rounded-xl border border-zinc-200 bg-white shadow-sm">
        {loading ? <LoadingState /> : error ? <div className="p-4"><ErrorState message={error} onRetry={() => setRevision((value) => value + 1)} /></div> : (
          <><div className="overflow-x-auto"><table className="w-full min-w-[900px] text-left"><thead className="border-b border-zinc-200 bg-zinc-50/70 text-[11px] uppercase tracking-wide text-zinc-500"><tr>{['Log ID','Admin','Action','Target','Target ID','Details','Created'].map((label) => <th key={label} className="px-4 py-3 font-bold">{label}</th>)}</tr></thead><tbody className="divide-y divide-zinc-100">{data.content.length === 0 ? <tr><td colSpan="7"><EmptyState /></td></tr> : data.content.map((log) => <tr key={log.id} className="text-sm text-zinc-700 hover:bg-zinc-50/60"><td className="px-4 py-3 font-mono text-xs">#{log.id}</td><td className="px-4 py-3 font-semibold text-zinc-900">{log.adminEmail}</td><td className="px-4 py-3"><StatusBadge tone="neutral">{readableAction(log.action)}</StatusBadge></td><td className="px-4 py-3">{log.targetType || '—'}</td><td className="px-4 py-3 font-mono text-xs">{log.targetId || '—'}</td><td className="px-4 py-3"><button type="button" onClick={() => setSelected(log)} className="max-w-56 truncate text-xs font-bold text-emerald-800 hover:underline">{log.details || 'View details'}</button></td><td className="whitespace-nowrap px-4 py-3 text-xs">{formatDate(log.createdAt)}</td></tr>)}</tbody></table></div><Pagination page={data.page} size={data.size || size} totalElements={data.totalElements} totalPages={data.totalPages} onPage={setPage} onSize={(value) => { setSize(value); setPage(0) }} /></>
        )}
      </section>
      <Modal open={Boolean(selected)} title={`Audit log #${selected?.id || ''}`} onClose={() => setSelected(null)}><dl className="grid grid-cols-[140px_1fr] gap-x-4 gap-y-3 text-sm"><dt className="text-zinc-500">Admin</dt><dd>{selected?.adminEmail}</dd><dt className="text-zinc-500">Action</dt><dd>{readableAction(selected?.action)}</dd><dt className="text-zinc-500">Target</dt><dd>{selected?.targetType || '—'} #{selected?.targetId || '—'}</dd><dt className="text-zinc-500">Details</dt><dd className="whitespace-pre-wrap break-words text-zinc-700">{selected?.details || 'No details supplied.'}</dd><dt className="text-zinc-500">Created</dt><dd>{formatDate(selected?.createdAt)}</dd></dl></Modal>
    </div>
  )
}
