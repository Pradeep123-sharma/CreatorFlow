export function BrandLogo({ dark = false }) {
  return (
    <a href="#" className="inline-flex items-center gap-2.5 group">
      <span
        className={`w-8 h-8 rounded-full flex items-center justify-center text-xs font-bold tracking-tight transition-transform duration-200 group-hover:scale-105 ${
          dark
            ? 'bg-[#F7F4EE] text-zinc-950'
            : 'bg-zinc-900 text-[#F7F4EE]'
        }`}
      >
        in
      </span>
      <span
        className={`font-bold text-lg tracking-tight ${
          dark ? 'text-[#F7F4EE]' : 'text-zinc-950'
        }`}
      >
        Influexa
      </span>
    </a>
  )
}
