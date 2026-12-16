import { useEffect, useMemo, useState } from 'react'
import { Search, ShieldBan, ShieldCheck, UserCog } from 'lucide-react'
import {
  getAdminUsers,
  updateAdminUserRole,
  updateAdminUserSuspension,
  verifyAdminUserEmail,
} from '../services/adminService'
import { getCurrentUser } from '../../services/authService'
import { formatDate } from '../adminUtils'
import {
  EmptyState, ErrorState, LoadingState, Modal, PageHeader,
  Pagination, StatusBadge, Toast,
} from '../components/AdminPrimitives'

export function AdminUsers() {
  const [search, setSearch] = useState('')
  const [debouncedSearch, setDebouncedSearch] = useState('')
  const [role, setRole] = useState('ALL')
  const [verified, setVerified] = useState('ALL')
  const [suspended, setSuspended] = useState('ALL')
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [data, setData] = useState({ content: [], totalElements: 0, totalPages: 0 })
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [revision, setRevision] = useState(0)
  const [currentUser, setCurrentUser] = useState(null)
  const [action, setAction] = useState(null)
  const [reason, setReason] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [toast, setToast] = useState(null)

  useEffect(() => {
    const timer = window.setTimeout(() => setDebouncedSearch(search), 350)
    return () => window.clearTimeout(timer)
  }, [search])
  useEffect(() => { getCurrentUser().then(setCurrentUser).catch(() => {}) }, [])
  useEffect(() => {
    let active = true
    getAdminUsers({
      search: debouncedSearch,
      role: role === 'ALL' ? undefined : role,
      verified: verified === 'ALL' ? undefined : verified === 'Verified',
      suspended: suspended === 'ALL' ? undefined : suspended === 'Suspended',
      page,
      size,
    }).then((result) => { if (active) setData(result) })
      .catch((requestError) => { if (active) setError(requestError.message) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [debouncedSearch, role, verified, suspended, page, size, revision])

  const openAction = (type, user) => {
    setReason('')
    setAction({ type, user })
  }
  const closeAction = () => { if (!submitting) setAction(null) }

  const runAction = async () => {
    if (!action) return
    setSubmitting(true)
    try {
      let updated
      if (action.type === 'role') {
        updated = await updateAdminUserRole(action.user.id, action.user.role === 'ADMIN' ? 'USER' : 'ADMIN')
      } else if (action.type === 'suspension') {
        updated = await updateAdminUserSuspension(action.user.id, !action.user.suspended, action.user.suspended ? null : reason)
      } else {
        updated = await verifyAdminUserEmail(action.user.id)
      }
      setData((current) => ({ ...current, content: current.content.map((row) => row.id === updated.id ? updated : row) }))
      setToast({ type: 'success', message: action.type === 'verify' ? 'Email marked as verified.' : action.type === 'suspension' ? (action.user.suspended ? 'User unsuspended.' : 'User suspended.') : 'User role updated.' })
      setAction(null)
    } catch (requestError) {
      setToast({ type: 'error', message: requestError.message })
    } finally { setSubmitting(false) }
  }

  const actionTitle = useMemo(() => {
    if (!action) return ''
    if (action.type === 'role') return `Change role for ${action.user.email}?`
    if (action.type === 'suspension') return action.user.suspended ? `Unsuspend ${action.user.email}?` : `Suspend ${action.user.email}?`
    return `Verify ${action.user.email}?`
  }, [action])

  return (
    <div className="space-y-5">
      <PageHeader title="Users" description="Manage account roles, verification, and suspension." />
      <section className="rounded-xl border border-zinc-200 bg-white shadow-sm">
        <div className="grid gap-3 border-b border-zinc-200 p-4 md:grid-cols-2 xl:grid-cols-[1fr_180px_180px_180px]">
          <label className="relative"><Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-zinc-400" /><input value={search} onChange={(event) => { setSearch(event.target.value); setPage(0); setLoading(true); setError('') }} placeholder="Search by email" className="h-10 w-full rounded-lg border border-zinc-200 pl-9 pr-3 text-sm outline-none focus:border-emerald-600" /></label>
          <select aria-label="Role" value={role} onChange={(event) => { setRole(event.target.value); setPage(0); setLoading(true); setError('') }} className="h-10 rounded-lg border border-zinc-200 px-3 text-sm"><option>ALL</option><option>USER</option><option>ADMIN</option></select>
          <select aria-label="Email verification" value={verified} onChange={(event) => { setVerified(event.target.value); setPage(0); setLoading(true); setError('') }} className="h-10 rounded-lg border border-zinc-200 px-3 text-sm"><option>ALL</option><option>Verified</option><option>Unverified</option></select>
          <select aria-label="Account status" value={suspended} onChange={(event) => { setSuspended(event.target.value); setPage(0); setLoading(true); setError('') }} className="h-10 rounded-lg border border-zinc-200 px-3 text-sm"><option>ALL</option><option>Active</option><option>Suspended</option></select>
        </div>
        {loading ? <LoadingState /> : error ? <div className="p-4"><ErrorState message={error} onRetry={() => setRevision((value) => value + 1)} /></div> : (
          <>
            <div className="overflow-x-auto">
              <table className="w-full min-w-[1050px] text-left">
                <thead className="border-b border-zinc-200 bg-zinc-50/70 text-[11px] uppercase tracking-wide text-zinc-500"><tr>{['User ID','Email','Role','Email','Status','Instagram','Monthly DMs','Registered','Actions'].map((label) => <th key={label} className="px-4 py-3 font-bold">{label}</th>)}</tr></thead>
                <tbody className="divide-y divide-zinc-100">
                  {data.content.length === 0 ? <tr><td colSpan="9"><EmptyState /></td></tr> : data.content.map((user) => {
                    const isSelf = currentUser?.id === user.id
                    return (
                      <tr key={user.id} className="text-sm text-zinc-700 hover:bg-zinc-50/60">
                        <td className="px-4 py-3 font-mono text-xs">#{user.id}</td>
                        <td className="max-w-56 px-4 py-3"><p className="truncate font-semibold text-zinc-900">{user.email}</p></td>
                        <td className="px-4 py-3"><StatusBadge tone={user.role === 'ADMIN' ? 'info' : 'neutral'}>{user.role}</StatusBadge></td>
                        <td className="px-4 py-3"><StatusBadge tone={user.emailVerified ? 'success' : 'warning'}>{user.emailVerified ? 'Verified' : 'Unverified'}</StatusBadge></td>
                        <td className="px-4 py-3"><StatusBadge tone={user.suspended ? 'danger' : 'success'}>{user.suspended ? 'Suspended' : 'Active'}</StatusBadge></td>
                        <td className="px-4 py-3">{user.connectedAccountsCount}</td>
                        <td className="px-4 py-3">{user.monthlyDmSentCount}</td>
                        <td className="whitespace-nowrap px-4 py-3 text-xs">{formatDate(user.createdAt)}</td>
                        <td className="px-4 py-3">
                          <div className="flex items-center gap-1">
                            <button type="button" disabled={isSelf} title={isSelf ? 'You cannot change your own role' : 'Change role'} onClick={() => openAction('role', user)} className="rounded-lg border border-zinc-200 p-2 text-zinc-600 hover:bg-white disabled:opacity-40"><UserCog className="h-4 w-4" /></button>
                            <button type="button" disabled={isSelf} title={isSelf ? 'You cannot suspend yourself' : user.suspended ? 'Unsuspend user' : 'Suspend user'} onClick={() => openAction('suspension', user)} className="rounded-lg border border-zinc-200 p-2 text-zinc-600 hover:bg-white disabled:opacity-40">{user.suspended ? <ShieldCheck className="h-4 w-4" /> : <ShieldBan className="h-4 w-4" />}</button>
                            {!user.emailVerified && <button type="button" onClick={() => openAction('verify', user)} className="rounded-lg border border-zinc-200 p-2 text-zinc-600 hover:bg-white" title="Verify email"><ShieldCheck className="h-4 w-4" /></button>}
                          </div>
                        </td>
                      </tr>
                    )
                  })}
                </tbody>
              </table>
            </div>
            <Pagination page={data.page} size={data.size || size} totalElements={data.totalElements} totalPages={data.totalPages} onPage={setPage} onSize={(value) => { setSize(value); setPage(0) }} />
          </>
        )}
      </section>
      <Modal open={Boolean(action)} title={actionTitle} onClose={closeAction} footer={
        <>
          <button type="button" onClick={closeAction} disabled={submitting} className="rounded-lg border border-zinc-200 px-4 py-2 text-sm font-semibold text-zinc-700">Cancel</button>
          <button type="button" onClick={runAction} disabled={submitting || (action?.type === 'suspension' && !action.user.suspended && !reason.trim())} className="rounded-lg bg-zinc-900 px-4 py-2 text-sm font-semibold text-white disabled:opacity-50">{submitting ? 'Saving…' : 'Confirm'}</button>
        </>
      }>
        {action?.type === 'suspension' && !action.user.suspended && <label className="block text-sm font-semibold text-zinc-700">Suspension reason<textarea value={reason} onChange={(event) => setReason(event.target.value)} rows="3" className="mt-2 w-full rounded-lg border border-zinc-200 px-3 py-2 text-sm font-normal outline-none focus:border-emerald-600" placeholder="Describe the reason" /></label>}
        {action?.type === 'role' && <p className="text-sm leading-6 text-zinc-600">This changes the account role to <strong>{action.user.role === 'ADMIN' ? 'USER' : 'ADMIN'}</strong>.</p>}
        {action?.type === 'verify' && <p className="text-sm leading-6 text-zinc-600">The user will be marked as verified immediately.</p>}
      </Modal>
      <Toast toast={toast} onClose={() => setToast(null)} />
    </div>
  )
}
