export function SectionHeading({
  eyebrow,
  title,
  highlight,
  description,
  align = 'center',
  action,
  className = '',
  highlightClassName= '',
}) {
  const isCenter = align === 'center'

  return (
    <div
      className={`${
        isCenter
          ? 'text-center max-w-2xl mx-auto'
          : 'flex flex-col md:flex-row md:items-end justify-between gap-6'
      } ${className}`}
    >
      <div className={isCenter ? '' : 'max-w-2xl'}>
        {eyebrow && (
          <p className="text-[11px] font-semibold uppercase tracking-[0.14em] text-emerald-700 mb-2.5">
            {eyebrow}
          </p>
        )}
        <h2 className="font-editorial text-3xl sm:text-5xl tracking-tight leading-[1.06] text-zinc-950 font-normal">
          {title}{' '}
          {highlight && (
            <span className={`italic ${highlightClassName}`}>{highlight}</span>
          )}
        </h2>
        {description && (
          <p className="mt-3.5 text-sm sm:text-base text-zinc-600 leading-relaxed">
            {description}
          </p>
        )}
      </div>
      {action && !isCenter && <div className="shrink-0">{action}</div>}
    </div>
  )
}
