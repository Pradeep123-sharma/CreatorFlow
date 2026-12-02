const VARIANTS = {
  primary:
    'bg-zinc-900 text-[#F7F4EE] hover:bg-zinc-800 border border-zinc-900 shadow-sm',
  secondary:
    'bg-white text-zinc-800 hover:bg-zinc-50 border border-zinc-300 shadow-[0_1px_2px_rgba(0,0,0,0.04)]',
  emerald:
    'bg-emerald-700 text-white hover:bg-emerald-800 border border-emerald-700 shadow-sm',
  light:
    'bg-[#F7F4EE] text-zinc-950 hover:bg-white border border-[#F7F4EE] shadow-sm',
  ghost:
    'bg-transparent text-zinc-700 hover:text-zinc-950 hover:bg-zinc-200/50 border border-transparent',
}

const SIZES = {
  sm: 'px-4 py-2 text-xs',
  md: 'px-5 py-2.5 text-sm',
  lg: 'px-7 py-3.5 text-sm',
}

export function Button({
  children,
  variant = 'primary',
  size = 'md',
  href,
  className = '',
  type = 'button',
  ...props
}) {
  const baseClasses =
    'inline-flex items-center justify-center gap-2 rounded-full font-semibold transition-all duration-150 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-700 whitespace-nowrap'
  const classes = `${baseClasses} ${VARIANTS[variant] || VARIANTS.primary} ${SIZES[size] || SIZES.md} ${className}`

  if (href) {
    return (
      <a href={href} className={classes} {...props}>
        {children}
      </a>
    )
  }

  return (
    <button type={type} className={classes} {...props}>
      {children}
    </button>
  )
}
