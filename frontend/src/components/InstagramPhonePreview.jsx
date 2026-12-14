import { ArrowRight, CheckCheck, Sparkles } from 'lucide-react'

export function InstagramPhonePreview({
  initials = 'CF',
  handle,
  sourceLabel,
  userMessage,
  commentReply,
  botReply,
  cardTitle,
  cardMeta,
  cardImageUrl,
  cardSubtitle,
  cardButtons = [],
  cardEnabled = false,
  ctaLabel,
  followUp,
  stat,
  onCtaClick,
  ctaTapped = false,
  followToUnlock,
  followToUnlockFollowButtonTitle = 'Follow',
  followToUnlockDoneButtonTitle = 'I followed',
}) {
  return (
    <div className="w-full max-w-[348px] rounded-[42px] border border-zinc-800 bg-zinc-950 p-3 shadow-[0_24px_60px_-15px_rgba(24,24,27,0.28)]">
      <div className="overflow-hidden rounded-[33px] bg-white">
        <div className="flex items-center justify-between border-b border-zinc-100 px-5 pb-2 pt-3 text-[11px] font-semibold text-zinc-900">
          <span>9:41</span>
          <div className="h-4 w-16 rounded-full bg-zinc-950" />
          <span>5G</span>
        </div>
        <div className="flex items-center justify-between border-b border-zinc-100 bg-white px-4 py-3">
          <div className="flex items-center gap-2.5">
            <div className="flex h-8 w-8 items-center justify-center rounded-full bg-emerald-100 text-xs font-bold text-emerald-800">
              {initials}
            </div>
            <div>
              <p className="text-xs font-bold text-zinc-950">@{handle}</p>
              <p className="text-[10px] text-zinc-500">Active now</p>
            </div>
          </div>
          <span className="inline-flex items-center gap-1 rounded-full border border-emerald-200 bg-emerald-50 px-2.5 py-0.5 text-[10px] font-semibold text-emerald-700">
            <Sparkles className="h-2.5 w-2.5" />
            Automated
          </span>
        </div>
        <div className="flex min-h-[348px] flex-col justify-between space-y-3 bg-[#FAF9F6] p-4">
          <div className="space-y-3">
            <div className="text-center text-[10px] font-medium text-zinc-400">
              {sourceLabel}
            </div>
            <div className="flex justify-end">
              <div className="max-w-[82%] rounded-2xl rounded-br-sm bg-zinc-900 px-3.5 py-2 text-xs text-white shadow-xs">
                {userMessage}
              </div>
            </div>
            {commentReply && (
              <div className="flex justify-start">
                <div className="max-w-[88%] rounded-2xl rounded-bl-sm border border-emerald-200 bg-emerald-50 px-3.5 py-2 text-xs text-emerald-950">
                  <p className="mb-1 text-[9px] font-semibold uppercase tracking-wide text-emerald-700">
                    Public reply preview
                  </p>
                  <p className="whitespace-pre-wrap">{commentReply}</p>
                </div>
              </div>
            )}
            <div className="flex justify-start">
              <div className="max-w-[88%] space-y-2.5 rounded-2xl rounded-bl-sm border border-zinc-200 bg-white px-3.5 py-2.5 text-xs text-zinc-800 shadow-xs">
                <p className="whitespace-pre-wrap leading-relaxed">{botReply}</p>
                {followToUnlock && (
                  <div className="rounded-xl border border-violet-200 bg-violet-50 p-2.5">
                    <p className="mb-1 text-[9px] font-bold uppercase tracking-wide text-violet-700">
                      Follow to unlock
                    </p>
                    <p className="whitespace-pre-wrap text-[11px] leading-4 text-violet-950">
                      {followToUnlock}
                    </p>
                    <span className="mt-2 block rounded-lg border border-violet-300 bg-white px-2.5 py-1.5 text-center text-[10px] font-semibold text-violet-800">
                      {followToUnlockFollowButtonTitle}
                    </span>
                    <span className="mt-1 block rounded-lg bg-violet-700 px-2.5 py-1.5 text-center text-[10px] font-semibold text-white">
                      {followToUnlockDoneButtonTitle}
                    </span>
                  </div>
                )}
                {(cardEnabled || ctaLabel || cardMeta || cardImageUrl) && (
                  <div className="rounded-xl border border-zinc-200/90 bg-[#F7F4EE] p-2.5">
                    {cardImageUrl && (
                      <img
                        src={cardImageUrl}
                        alt=""
                        className="mb-2 max-h-24 w-full rounded-lg object-cover"
                      />
                    )}
                    <p className="text-[11px] font-bold text-zinc-950">
                      {cardTitle || 'A link from the creator'}
                    </p>
                    {cardSubtitle && (
                      <p className="mt-0.5 text-[10px] text-zinc-500">{cardSubtitle}</p>
                    )}
                    <p className="mt-0.5 break-all text-[10px] text-zinc-500">
                      {cardMeta}
                    </p>
                    {(cardButtons.length > 0 ? cardButtons : [ctaLabel || (cardMeta ? 'Open link' : '')])
                      .filter(Boolean)
                      .map((label, index) => (
                        <button
                          type="button"
                          key={`${label}-${index}`}
                          onClick={onCtaClick}
                          className={`mt-2 flex w-full items-center justify-center gap-1 rounded-lg px-2.5 py-1.5 text-[11px] font-semibold transition-colors ${
                            ctaTapped
                              ? 'bg-zinc-900 text-white'
                              : 'bg-emerald-700 text-white hover:bg-emerald-800'
                          }`}
                        >
                          {ctaTapped && index === 0 ? (
                            <>
                              <CheckCheck className="h-3.5 w-3.5" />
                              Opened in Browser
                            </>
                          ) : (
                            <>
                              {label}
                              <ArrowRight className="h-3 w-3" />
                            </>
                          )}
                        </button>
                      ))}
                  </div>
                )}
              </div>
            </div>
            {followUp && (
              <div className="flex justify-end">
                <div className="rounded-2xl rounded-br-sm bg-zinc-900 px-3.5 py-2 text-xs text-white">
                  {followUp}
                </div>
              </div>
            )}
          </div>
          <div className="flex items-center justify-between border-t border-zinc-200/80 pt-2 text-[10px] font-medium text-zinc-500">
            <span>{stat}</span>
            <span className="font-semibold text-emerald-700">
              Meta Official API
            </span>
          </div>
        </div>
      </div>
    </div>
  )
}
