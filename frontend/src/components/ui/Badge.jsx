const TONE_MAP = {
  neutral: 'bg-white border-zinc-200 text-zinc-700',
  emerald: 'bg-emerald-50 border-emerald-200/80 text-emerald-800',
  amber: 'bg-amber-50 border-amber-200/80 text-amber-800',
  rose: 'bg-rose-50 border-rose-200/80 text-rose-800',
  indigo: 'bg-indigo-50 border-indigo-200/80 text-indigo-800',
  dark: 'bg-zinc-900 border-zinc-800 text-zinc-100',
}

export function Badge({
  children,
  tone = 'neutral',
  dot = false,
  className = '',
}) {
  const toneClasses = TONE_MAP[tone] || TONE_MAP.neutral

  return (
    <span
      className={`inline-flex items-center gap-2 px-3 py-1 rounded-full border text-xs font-medium shadow-[0_1px_2px_rgba(0,0,0,0.03)] ${toneClasses} ${className}`}
    >
      {dot && (
        <span
          className={`w-1.5 h-1.5 rounded-full ${
            tone === 'dark' ? 'bg-emerald-400' : 'bg-emerald-600'
          }`}
        />
      )}
      {children}
    </span>
  )
}
