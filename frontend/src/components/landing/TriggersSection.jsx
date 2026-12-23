import { Clapperboard, Image, MessageCircle, Sparkles } from 'lucide-react'
import { TRIGGER_SURFACES } from '../../data/landingData'
import { Container } from '../ui/Container'
import { SectionHeading } from '../ui/SectionHeading'
import funky from '../../assets/funky.png'

const SURFACE_ICONS = {
  reels: Clapperboard,
  posts: Image,
  stories: Sparkles,
  dms: MessageCircle,
}

const CARD_STYLES = {
  reels: {
    card: 'bg-[#DFB2F2]',
    icon: 'bg-[#D4FF3F]',
    badge: 'bg-[#FF7D72]',
  },
  posts: {
    card: 'bg-[#FFB4AD]',
    icon: 'bg-[#CB83E8]',
    badge: 'bg-[#D4FF3F]',
  },
  stories: {
    card: 'bg-[#EDD0FA]',
    icon: 'bg-[#FF7D72]',
    badge: 'bg-[#D4FF3F]',
  },
  dms: {
    card: 'bg-[#E5FF8A]',
    icon: 'bg-[#CB83E8]',
    badge: 'bg-[#FF7D72]',
  },
}

export function TriggersSection() {
  return (
    <section id="triggers" className="clay-triggers relative overflow-hidden
        border-y border-black/5
        px-4 py-16
        sm:px-6 sm:py-20
        lg:px-8 lg:py-24">
      <Container>
        {/* HEADER */}
        <div className="relative">

          <div className="relative z-10 max-w-2xl"></div>
          <SectionHeading
            eyebrow="Every Entry Point"
            title="Auto-reply wherever followers"
            highlight="ask for your link"
            description="Attach an editorial DM reply to a single Reel, a carousel post, your Stories, or direct messages—built cleanly on Meta’s official API."
            align="left"
            highlightClassName='underline decoration-[#FF7D72] decoration-[3px] underline-offset-4'
          />

          {/* DECORATIVE IMAGE */}
          <div
            className="
              pointer-events-none
              absolute
              right-0 top-0
              overflow-hidden
              h-36 w-full max-w-[390px]
              rounded-[28px] sm:rounded-[36px]
              border-8 sm:border-10 
              border-[#F0D9FF]
              bg-[#F0D9FF]
              items-center justify-center
              sm:flex
              lg:h-44 lg:w-44
            "
          >
            <img
              src={funky}
              alt=""
              aria-hidden="true"
              className="
                h-full w-full
                object-contain
                drop-shadow-[0_12px_15px_rgba(15,15,18,0.15)]
                rounded-[18px] sm:rounded-[25px]
              "
            />
          </div>

        </div>

        {/* TRIGGER CARDS */}
        <div
          className="
            mt-9 sm:mt-12
            grid
            grid-cols-1
            gap-5
            sm:grid-cols-2
            xl:grid-cols-4
          "
        >
          {TRIGGER_SURFACES.map((item) => {
            const Icon = SURFACE_ICONS[item.id] || MessageCircle
            const style = CARD_STYLES[item.id] || CARD_STYLES.dms

            return (
              <article
                key={item.id}
                className={`
                  clay-card group
                  flex min-w-0 flex-col
                  rounded-[28px]
                  border border-white/40
                  ${style.card}
                  p-5
                  sm:p-5
                  lg:p-5
                  transition-all duration-300
                  hover:-translate-y-2
                  hover:shadow-[0_24px_40px_rgba(15,15,18,0.2)]
                `}
              >
                {/* ICON + KEYWORD */}
                <div className="flex items-center justify-between gap-2">

                  <span
                    className={`
                      flex h-9 w-9 shrink-0
                      items-center justify-center
                      rounded-2xl
                      ${style.icon}
                      border border-white/50
                      text-zinc-950
                      shadow-[0_5px_10px_rgba(15,15,18,0.12),inset_2px_2px_5px_rgba(255,255,255,0.5)]
                      transition-transform duration-300
                      group-hover:rotate-6 group-hover:scale-110
                    `}
                  >
                    <Icon className="h-4 w-4" />
                  </span>

                  <span
                    className={`
                      rounded-full
                      px-2.5 py-1
                      text-[9px] font-bold
                      tracking-wide
                      text-zinc-950
                      shadow-[0_4px_8px_rgba(15,15,18,0.12)]
                      ${style.badge}
                    `}
                  >
                    {item.keyword}
                  </span>
                </div>

                {/* CARD CONTENT */}
                <div className="mt-8 flex-1">

                  <p
                    className="
                      text-[10px]
                      font-bold
                      uppercase
                      tracking-[0.13em]
                      text-zinc-700
                    "
                  >
                    {item.surface}
                  </p>

                  <h3
                    className="
                      mt-2
                      text-base
                      font-semibold
                      leading-snug
                      tracking-tight
                      text-zinc-950
                    "
                  >
                    {item.title}
                  </h3>

                  <p
                    className="
                      mt-2
                      text-xs
                      leading-[1.65]
                      text-zinc-800
                    "
                  >
                    {item.description}
                  </p>
                </div>

                {/* EXISTING TRIGGER PREVIEW - PRESERVED */}
                <div
                  className="
                    mt-5
                    rounded-xl
                    border border-white/40
                    bg-white/30
                    p-3
                  "
                >
                  <div className="flex items-center justify-between gap-2 text-[10px]">
                    <span className="font-bold text-zinc-900">
                      {item.previewUser}
                    </span>

                    <span className="font-semibold text-emerald-800">
                      Matched
                    </span>
                  </div>

                  <p className="mt-1.5 text-[10px] leading-relaxed text-zinc-700">
                    “{item.previewReply}”
                  </p>
                </div>

              </article>
            )
          })}
        </div>
      </Container>
    </section>
  )
}
