import { ChevronLeft, ChevronRight, Inbox, LoaderCircle, RefreshCw, X } from 'lucide-react'

export function PageHeader({ eyebrow = 'Administration', title, description, action }) {
  return (
    <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-end">
      <div>
        <p className="text-xs font-semibold uppercase tracking-[0.16em] text-emerald-800">{eyebrow}</p>
        <h1 className="mt-2 font-editorial text-4xl text-zinc-950 sm:text-5xl">{title}</h1>
        {description && <p className="mt-3 max-w-2xl text-sm leading-6 text-zinc-600">{description}</p>}
      </div>
      {action}
    </div>
  )
}

export function LoadingState({ label = 'Loading data…' }) {
  return (
    <div className="flex min-h-48 items-center justify-center rounded-2xl border border-zinc-200/80 bg-white/80 text-sm text-zinc-500 shadow-sm">
      <LoaderCircle className="mr-2 h-4 w-4 animate-spin text-emerald-700" />{label}
    </div>
  )
}

export function ErrorState({ message, onRetry }) {
  return (
    <div role="alert" className="rounded-2xl border border-red-200 bg-red-50 px-5 py-8 text-center">
      <p className="text-sm font-medium text-red-800">{message || 'Unable to load data.'}</p>
      {onRetry && <button type="button" onClick={onRetry} className="mt-4 inline-flex items-center gap-2 rounded-lg border border-red-200 bg-white px-3 py-2 text-sm font-semibold text-red-800"><RefreshCw className="h-4 w-4" />Try again</button>}
    </div>
  )
}

export function EmptyState({ title = 'No records found', description = 'Try changing the filters or search term.' }) {
  return (
    <div className="px-5 py-14 text-center">
      <Inbox className="mx-auto h-8 w-8 text-zinc-300" />
      <h3 className="mt-3 font-semibold text-zinc-800">{title}</h3>
      <p className="mt-1 text-sm text-zinc-500">{description}</p>
    </div>
  )
}

export function StatusBadge({ children, tone = 'neutral' }) {
  const tones = {
    success: 'border-emerald-200 bg-emerald-50 text-emerald-800',
    warning: 'border-amber-200 bg-amber-50 text-amber-800',
    danger: 'border-red-200 bg-red-50 text-red-800',
    info: 'border-blue-200 bg-blue-50 text-blue-800',
    neutral: 'border-zinc-200 bg-zinc-100 text-zinc-700',
  }
  return <span className={`inline-flex whitespace-nowrap rounded-full border px-2.5 py-1 text-[11px] font-bold ${tones[tone]}`}>{children}</span>
}

export function Pagination({ page, size, totalElements, totalPages, onPage, onSize }) {
  const first = totalElements === 0 ? 0 : page * size + 1
  const last = Math.min((page + 1) * size, totalElements)
  return (
    <div className="flex flex-col gap-3 border-t border-zinc-200 px-4 py-3 sm:flex-row sm:items-center sm:justify-between">
      <div className="flex items-center gap-2 text-xs text-zinc-500">
        <span>{first}-{last} of {totalElements}</span>
        <select aria-label="Rows per page" value={size} onChange={(event) => onSize(Number(event.target.value))} className="rounded-lg border border-zinc-200 bg-white px-2 py-1.5 text-xs text-zinc-700">
          {[10,20,50,100].map((option) => <option key={option} value={option}>{option} rows</option>)}
        </select>
      </div>
      <div className="flex items-center gap-2">
        <button type="button" disabled={page <= 0} onClick={() => onPage(page - 1)} className="rounded-lg border border-zinc-200 bg-white p-2 text-zinc-600 disabled:opacity-40"><ChevronLeft className="h-4 w-4" /></button>
        <span className="px-2 text-xs font-semibold text-zinc-600">Page {page + 1} of {Math.max(totalPages, 1)}</span>
        <button type="button" disabled={page + 1 >= totalPages} onClick={() => onPage(page + 1)} className="rounded-lg border border-zinc-200 bg-white p-2 text-zinc-600 disabled:opacity-40"><ChevronRight className="h-4 w-4" /></button>
      </div>
    </div>
  )
}

export function Modal({ open, title, children, onClose, footer }) {
  if (!open) return null
  return (
    <div className="fixed inset-0 z-[80] flex items-center justify-center bg-zinc-950/40 p-4" role="dialog" aria-modal="true" aria-labelledby="admin-modal-title" onMouseDown={(event) => event.target === event.currentTarget && onClose()}>
      <div className="max-h-[85vh] w-full max-w-lg overflow-hidden rounded-2xl border border-zinc-200 bg-white shadow-2xl">
        <div className="flex items-center justify-between border-b border-zinc-200 px-5 py-4">
          <h2 id="admin-modal-title" className="font-semibold text-zinc-950">{title}</h2>
          <button type="button" aria-label="Close" onClick={onClose} className="rounded-lg p-1.5 text-zinc-500 hover:bg-zinc-100"><X className="h-4 w-4" /></button>
        </div>
        <div className="max-h-[60vh] overflow-y-auto px-5 py-5">{children}</div>
        {footer && <div className="flex justify-end gap-2 border-t border-zinc-200 px-5 py-4">{footer}</div>}
      </div>
    </div>
  )
}

export function Toast({ toast, onClose }) {
  if (!toast) return null
  const danger = toast.type === 'error'
  return (
    <div role="status" className={`fixed bottom-5 right-5 z-[90] max-w-sm rounded-xl border px-4 py-3 shadow-lg ${danger ? 'border-red-200 bg-red-50 text-red-800' : 'border-emerald-200 bg-emerald-50 text-emerald-900'}`}>
      <div className="flex items-start gap-3">
        <p className="text-sm font-medium">{toast.message}</p>
        <button type="button" aria-label="Dismiss" onClick={onClose} className="opacity-60"><X className="h-4 w-4" /></button>
      </div>
    </div>
  )
}
