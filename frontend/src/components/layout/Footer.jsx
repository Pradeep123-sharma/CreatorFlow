import { FOOTER_COLUMNS } from '../../data/landingData'
import { BrandLogo } from '../ui/BrandLogo'
import { Container } from '../ui/Container'

export function Footer() {
  return (
    <footer className="bg-[#F7F4EE] border-t border-zinc-200 pt-16 pb-8 overflow-hidden">
      <Container>
        <div className="grid grid-cols-2 md:grid-cols-6 gap-10 pb-14 border-b border-zinc-200">
          <div className="col-span-2 space-y-4">
            <BrandLogo />
            <p className="text-sm text-zinc-600 max-w-xs leading-relaxed">
              Editorial-grade Instagram DM automation for creators, educators,
              and boutique brands. Official Meta Graph API partner.
            </p>
            <div className="inline-flex items-center gap-2 px-3 py-1.5 rounded-full bg-white border border-zinc-200 text-xs font-medium text-zinc-700">
              <span className="w-2 h-2 rounded-full bg-emerald-600" />
              All Graph API systems operational
            </div>
          </div>

          {FOOTER_COLUMNS.map((col) => (
            <div key={col.heading} className="space-y-3">
              <p className="text-xs font-semibold uppercase tracking-wider text-zinc-900">
                {col.heading}
              </p>
              <ul className="space-y-2.5 text-sm text-zinc-600">
                {col.links.map((link) => (
                  <li key={link.label}>
                    <a
                      href={link.href}
                      className="hover:text-zinc-950 transition-colors"
                    >
                      {link.label}
                    </a>
                  </li>
                ))}
              </ul>
            </div>
          ))}
        </div>

        <div className="pt-6 flex flex-col sm:flex-row items-center justify-between gap-4 text-xs text-zinc-500">
          <p>
            &copy; {new Date().getFullYear()} Influexa Studio. Built on Meta’s
            official Instagram API.
          </p>
          <div className="flex items-center gap-5">
            <a href="/privacy" className="hover:text-zinc-900 transition-colors">
              Privacy
            </a>
            <a href="/terms" className="hover:text-zinc-900 transition-colors">
              Terms
            </a>
            <a href="/data-removal" className="hover:text-zinc-900 transition-colors">
              Data Removal
            </a>
          </div>
        </div>

        {/* Subtle Editorial Watermark */}
        <div
          aria-hidden="true"
          className="mt-10 select-none text-center font-editorial text-[64px] sm:text-[112px] lg:text-[148px] leading-none tracking-tight text-zinc-900/[0.045]"
        >
          INFLUEXA
        </div>
      </Container>
    </footer>
  )
}
