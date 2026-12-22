import {
  ArrowUpRight,
  Check,
  ChevronRight,
  FilePlus2,
  Inbox,
} from 'lucide-react'

export function PageHeading({ eyebrow, title, description, action }) {
  return (
    <div className="flex flex-col justify-between gap-5 sm:flex-row sm:items-end">
      <div>
        <p className="text-xs font-semibold uppercase tracking-[0.16em] text-emerald-800">
          {eyebrow}
        </p>
        <h1 className="mt-2 font-editorial text-4xl text-zinc-950 sm:text-5xl">
          {title}
        </h1>
        {description && (
          <p className="mt-3 max-w-2xl text-sm leading-6 text-zinc-600">
            {description}
          </p>
        )}
      </div>
      {action}
    </div>
  )
}

export function Panel({ title, description, action, children, className = '' }) {
  return (
    <section
      className={`clay-panel rounded-2xl border border-zinc-200/80 bg-white/80 p-5 shadow-sm sm:p-6 ${className}`}
    >
      {(title || action) && (
        <div className="mb-5 flex items-start justify-between gap-4">
          <div>
            {title && (
              <h2 className="text-sm font-bold text-zinc-900">{title}</h2>
            )}
            {description && (
              <p className="mt-1 text-xs leading-5 text-zinc-500">
                {description}
              </p>
            )}
          </div>
          {action}
        </div>
      )}
      {children}
    </section>
  )
}

export function PrimaryButton({
  children,
  type = 'button',
  onClick,
  disabled = false,
  className = '',
}) {
  return (
    <button
      type={type}
      onClick={onClick}
      disabled={disabled}
      className={`inline-flex items-center justify-center gap-2 rounded-full bg-zinc-900 px-5 py-3 text-sm font-semibold text-[#F7F4EE] transition hover:bg-zinc-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-700 disabled:cursor-not-allowed disabled:opacity-50 ${className}`}
    >
      {children}
    </button>
  )
}

export function SecondaryButton({
  children,
  onClick,
  disabled = false,
  className = '',
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      disabled={disabled}
      className={`inline-flex items-center justify-center gap-2 rounded-full border border-zinc-300 bg-white px-4 py-2.5 text-sm font-semibold text-zinc-700 transition hover:border-zinc-400 hover:bg-zinc-50 hover:text-zinc-950 disabled:cursor-not-allowed disabled:opacity-50 ${className}`}
    >
      {children}
    </button>
  )
}

export function EmptyState({ title, description, action, icon: Icon = Inbox }) {
  return (
    <div className="rounded-2xl border border-dashed border-zinc-300 bg-[#FAF9F6] px-5 py-10 text-center">
      <span className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-emerald-100 text-emerald-800">
        <Icon className="h-5 w-5" />
      </span>
      <h3 className="mt-4 font-editorial text-2xl text-zinc-950">{title}</h3>
      <p className="mx-auto mt-2 max-w-md text-sm leading-6 text-zinc-600">
        {description}
      </p>
      {action && <div className="mt-5">{action}</div>}
    </div>
  )
}

export function StatusBadge({ active, children }) {
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-semibold ${
        active
          ? 'bg-emerald-100 text-emerald-800'
          : 'bg-zinc-100 text-zinc-600'
      }`}
    >
      {active ? <Check className="h-3 w-3" /> : null}
      {children}
    </span>
  )
}

export function Toggle({ checked, onChange, label, disabled = false }) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      aria-label={label}
      disabled={disabled}
      onClick={() => onChange(!checked)}
      className={`relative inline-flex h-6 w-11 shrink-0 items-center rounded-full transition ${
        checked ? 'bg-emerald-700' : 'bg-zinc-300'
      }`}
    >
      <span
        className={`inline-block h-4 w-4 rounded-full bg-white shadow transition-transform ${
          checked ? 'translate-x-6' : 'translate-x-1'
        }`}
      />
    </button>
  )
}

export function TableEmptyRow({ colSpan, children }) {
  return (
    <tr>
      <td
        colSpan={colSpan}
        className="px-5 py-12 text-center text-sm text-zinc-500"
      >
        {children}
      </td>
    </tr>
  )
}

export function CreateAction({ children = 'Create automation', onClick }) {
  return (
    <PrimaryButton onClick={onClick}>
      <FilePlus2 className="h-4 w-4" />
      {children}
      <ArrowUpRight className="h-4 w-4" />
    </PrimaryButton>
  )
}

export function InlineLink({ children, onClick }) {
  return (
    <button
      type="button"
      onClick={onClick}
      className="inline-flex items-center gap-1 text-sm font-semibold text-emerald-800 transition hover:text-emerald-950"
    >
      {children}
      <ChevronRight className="h-4 w-4" />
    </button>
  )
}
