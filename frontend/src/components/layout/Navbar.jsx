import { useState } from 'react'
import { Menu, X, ArrowUpRight } from 'lucide-react'
import { NAV_ITEMS } from '../../data/landingData'
import { BrandLogo } from '../ui/BrandLogo'
import { Button } from '../ui/Button'
import { Container } from '../ui/Container'

export function Navbar({ onOpenAuth }) {
  const [mobileOpen, setMobileOpen] = useState(false)

  const handleLinkClick = () => {
    setMobileOpen(false)
  }

  return (
    <header className="sticky top-0 z-50 bg-[#F7F4EE]/90 backdrop-blur-md border-b border-zinc-200/80">
      <Container>
        <div className="h-16 flex items-center justify-between gap-4">
          <BrandLogo />

          <nav
            aria-label="Primary Navigation"
            className="hidden lg:flex items-center gap-7 text-sm font-medium text-zinc-600"
          >
            {NAV_ITEMS.map((item) => (
              <a
                key={item.href}
                href={item.href}
                className="hover:text-zinc-950 transition-colors"
              >
                {item.label}
              </a>
            ))}
          </nav>

          <div className="hidden md:flex items-center gap-2.5">
            <Button
              variant="ghost"
              size="sm"
              onClick={() => onOpenAuth('login')}
            >
              Log in
            </Button>
            <Button
              variant="primary"
              size="sm"
              onClick={() => onOpenAuth('signup')}
            >
              Start Free
              <ArrowUpRight className="w-3.5 h-3.5" />
            </Button>
          </div>

          <button
            type="button"
            aria-label={mobileOpen ? 'Close menu' : 'Open menu'}
            aria-expanded={mobileOpen}
            onClick={() => setMobileOpen((prev) => !prev)}
            className="lg:hidden p-2 rounded-full border border-zinc-300 bg-white text-zinc-900 hover:bg-zinc-50 transition"
          >
            {mobileOpen ? (
              <X className="w-5 h-5" />
            ) : (
              <Menu className="w-5 h-5" />
            )}
          </button>
        </div>
      </Container>

      {mobileOpen && (
        <div className="lg:hidden border-t border-zinc-200 bg-[#F7F4EE] px-4 py-5 animate-fade-up">
          <Container className="px-0 space-y-2">
            {NAV_ITEMS.map((item) => (
              <a
                key={item.href}
                href={item.href}
                onClick={handleLinkClick}
                className="block py-2 text-sm font-medium text-zinc-800 hover:text-emerald-700 transition-colors"
              >
                {item.label}
              </a>
            ))}
            <div className="pt-3 flex flex-col sm:flex-row gap-2.5 border-t border-zinc-200">
              <Button
                variant="secondary"
                className="w-full"
                onClick={() => {
                  setMobileOpen(false)
                  onOpenAuth('login')
                }}
              >
                Log in
              </Button>
              <Button
                variant="primary"
                className="w-full"
                onClick={() => {
                  setMobileOpen(false)
                  onOpenAuth('signup')
                }}
              >
                Connect Instagram Free
              </Button>
            </div>
          </Container>
        </div>
      )}
    </header>
  )
}
