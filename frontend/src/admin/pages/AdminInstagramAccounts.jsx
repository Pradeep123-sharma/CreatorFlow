import { useEffect, useState } from 'react'
import { Search } from 'lucide-react'
import { getAdminInstagramAccounts } from '../services/adminService'
import { formatDate } from '../adminUtils'
import { EmptyState, ErrorState, LoadingState, PageHeader, Pagination, StatusBadge } from '../components/AdminPrimitives'

export function AdminInstagramAccounts() {
  const [search, setSearch] = useState('')
  const [debouncedSearch, setDebouncedSearch] = useState('')
  const [health, setHealth] = useState('ALL')
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [data, setData] = useState({ content: [], totalElements: 0, totalPages: 0 })
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [revision, setRevision] = useState(0)
  useEffect(() => { const timer = setTimeout(() => setDebouncedSearch(search), 350); return () => clearTimeout(timer) }, [search])
  useEffect(() => {
    let active = true
    getAdminInstagramAccounts({ search: debouncedSearch, health, page, size })
      .then((result) => { if (active) setData(result) })
      .catch((requestError) => { if (active) setError(requestError.message) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [debouncedSearch, health, page, size, revision])

  return (
    <div className="space-y-5">
      <PageHeader title="Instagram Accounts" description="Monitor account health and token refresh status." />
      <section className="rounded-xl border border-zinc-200 bg-white shadow-sm">
        <div className="grid gap-3 border-b border-zinc-200 p-4 sm:grid-cols-[1fr_180px]">
          <label className="relative"><Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-zinc-400" /><input value={search} onChange={(event) => { setSearch(event.target.value); setPage(0); setLoading(true); setError('') }} placeholder="Search owner or username" className="h-10 w-full rounded-lg border border-zinc-200 pl-9 pr-3 text-sm outline-none focus:border-emerald-600" /></label>
          <select value={health} onChange={(event) => { setHealth(event.target.value); setPage(0); setLoading(true); setError('') }} className="h-10 rounded-lg border border-zinc-200 px-3 text-sm"><option>ALL</option><option>EXPIRING</option><option>ERROR</option></select>
        </div>
        {loading ? <LoadingState /> : error ? <div className="p-4"><ErrorState message={error} onRetry={() => setRevision((value) => value + 1)} /></div> : (
          <>
            <div className="overflow-x-auto"><table className="w-full min-w-[1050px] text-left">
              <thead className="border-b border-zinc-200 bg-zinc-50/70 text-[11px] uppercase tracking-wide text-zinc-500"><tr>{['Account ID','Owner','Username','Instagram User ID','Token expiry','Expired','Last refresh','Refresh error','Created'].map((label) => <th key={label} className="px-4 py-3 font-bold">{label}</th>)}</tr></thead>
              <tbody className="divide-y divide-zinc-100">{data.content.length === 0 ? <tr><td colSpan="9"><EmptyState /></td></tr> : data.content.map((account) => (
                <tr key={account.id} className="text-sm text-zinc-700 hover:bg-zinc-50/60">
                  <td className="px-4 py-3 font-mono text-xs">#{account.id}</td><td className="px-4 py-3 font-semibold text-zinc-900">{account.ownerEmail}</td><td className="px-4 py-3">@{account.username}</td><td className="px-4 py-3 font-mono text-xs">{account.igUserId}</td>
                  <td className="whitespace-nowrap px-4 py-3 text-xs">{formatDate(account.tokenExpiresAt)}</td><td className="px-4 py-3"><StatusBadge tone={account.expired ? 'danger' : 'success'}>{account.expired ? 'Expired' : 'Valid'}</StatusBadge></td>
                  <td className="whitespace-nowrap px-4 py-3 text-xs">{formatDate(account.tokenRefreshAttemptedAt)}</td><td className="max-w-48 px-4 py-3"><span className="line-clamp-2 text-xs text-red-700">{account.tokenRefreshError || '—'}</span></td><td className="whitespace-nowrap px-4 py-3 text-xs">{formatDate(account.createdAt)}</td>
                </tr>
              ))}</tbody>
            </table></div>
            <Pagination page={data.page} size={data.size || size} totalElements={data.totalElements} totalPages={data.totalPages} onPage={setPage} onSize={(value) => { setSize(value); setPage(0) }} />
          </>
        )}
      </section>
    </div>
  )
}
