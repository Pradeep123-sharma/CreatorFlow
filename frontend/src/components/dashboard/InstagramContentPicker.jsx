import { useCallback, useEffect, useRef, useState } from 'react'
import {
  AlertCircle,
  Check,
  ChevronLeft,
  ChevronRight,
  Clapperboard,
  Image as ImageIcon,
  LoaderCircle,
  Play,
  RefreshCw,
  X,
} from 'lucide-react'
import {
  fetchInstagramContent,
  getInstagramThumbnailUrl,
} from '../../services/instagramContentService'
import { EmptyState, Panel, SecondaryButton } from './DashboardPrimitives'

const filters = [
  { id: 'REEL', label: 'Reels', icon: Clapperboard },
  { id: 'POST', label: 'Posts', icon: ImageIcon },
]

const emptyPage = { items: [], nextCursor: null, hasNext: false, loaded: false }

export function InstagramContentPicker({
  accountId,
  selectedIds,
  onToggleSelection,
}) {
  const [filter, setFilter] = useState('REEL')
  const [pages, setPages] = useState({ REEL: emptyPage, POST: emptyPage })
  const [loading, setLoading] = useState(false)
  const [errors, setErrors] = useState({ REEL: '', POST: '' })
  const [failedImages, setFailedImages] = useState(() => new Set())
  const carouselRef = useRef(null)
  const requestId = useRef(0)
  const currentPage = pages[filter]
  const error = errors[filter]

  const loadPage = useCallback(async ({ refresh = false, after } = {}) => {
    if (!accountId) return
    const request = ++requestId.current
    setLoading(true)
    setErrors((current) => ({ ...current, [filter]: '' }))
    if (refresh) {
      setFailedImages(new Set())
    }

    try {
      const result = await fetchInstagramContent({
        accountId,
        type: filter,
        after,
        refresh,
      })
      if (request !== requestId.current) return
      setPages((current) => {
        const previous = current[filter]
        const items = refresh || !after
          ? result.items || []
          : [...previous.items, ...(result.items || [])]
        return {
          ...current,
          [filter]: {
            items,
            nextCursor: result.nextCursor || null,
            hasNext: Boolean(result.hasNext),
            loaded: true,
          },
        }
      })
    } catch (loadError) {
      if (request === requestId.current) {
        setErrors((current) => ({ ...current, [filter]: loadError.message }))
      }
    } finally {
      setLoading(false)
    }
  }, [accountId, filter])

  useEffect(() => {
    if (!accountId || currentPage.loaded) return undefined
    let cancelled = false
    const request = ++requestId.current
    fetchInstagramContent({ accountId, type: filter })
      .then((result) => {
        if (cancelled || request !== requestId.current) return
        setPages((current) => ({
          ...current,
          [filter]: {
            items: result.items || [],
            nextCursor: result.nextCursor || null,
            hasNext: Boolean(result.hasNext),
            loaded: true,
          },
        }))
      })
      .catch((loadError) => {
        if (!cancelled && request === requestId.current) {
          setErrors((current) => ({ ...current, [filter]: loadError.message }))
        }
      })
    return () => {
      cancelled = true
    }
  }, [accountId, currentPage.loaded, filter])

  const scrollCarousel = (direction) => {
    carouselRef.current?.scrollBy({
      left: direction * 300,
      behavior: 'smooth',
    })
  }

  const selectedItems = Object.values(pages)
    .flatMap((page) => page.items)
    .filter((item) => selectedIds.includes(item.id))

  return (
    <Panel
      title="Step 3 · Choose Instagram content"
      description="Select one or more Reels or Posts. Leave every item unselected to apply this rule to all content."
    >
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <div className="flex gap-2" aria-label="Filter Instagram content">
          {filters.map(({ id, label, icon: Icon }) => (
            <button
              type="button"
              key={id}
              onClick={() => setFilter(id)}
              aria-pressed={filter === id}
              className={`inline-flex items-center gap-1.5 rounded-full px-3.5 py-2 text-xs font-semibold transition ${
                filter === id
                  ? 'bg-zinc-900 text-white'
                  : 'border border-zinc-200 bg-white text-zinc-600 hover:bg-zinc-50'
              }`}
            >
              <Icon className="h-3.5 w-3.5" />
              {label}
            </button>
          ))}
        </div>
        <div className="flex items-center gap-2">
          <span className="text-xs font-medium text-zinc-500" aria-live="polite">
            {selectedIds.length} selected
          </span>
          <SecondaryButton
            onClick={() => loadPage({ refresh: true })}
            disabled={loading || !accountId || !currentPage.loaded}
            className="!px-3 !py-2 text-xs"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
            Refresh
          </SecondaryButton>
        </div>
      </div>

      {selectedIds.length > 0 && (
        <div className="mb-4 rounded-xl border border-emerald-200 bg-emerald-50/70 p-3">
          <p className="mb-2 text-xs font-semibold text-emerald-950">
            Selected content
          </p>
          <div className="flex flex-wrap gap-2">
            {selectedIds.map((id) => {
              const item = selectedItems.find((selectedItem) => selectedItem.id === id)
              return (
                <span
                  key={id}
                  className="inline-flex max-w-full items-center gap-1.5 rounded-full bg-white px-2.5 py-1 text-[11px] font-medium text-emerald-900"
                >
                  <span className="max-w-48 truncate">
                    {item?.caption?.trim() || id}
                  </span>
                  <button
                    type="button"
                    aria-label={`Remove selected media ${id}`}
                    onClick={() => onToggleSelection(id)}
                    className="rounded-full p-0.5 hover:bg-emerald-100"
                  >
                    <X className="h-3 w-3" />
                  </button>
                </span>
              )
            })}
          </div>
        </div>
      )}

      {!accountId ? (
        <EmptyState
          title="Select an Instagram account"
          description="Choose a connected account above to load its Posts and Reels."
          icon={ImageIcon}
        />
      ) : error ? (
        <div
          role="alert"
          className="rounded-xl border border-red-200 bg-red-50 px-4 py-4 text-sm text-red-800"
        >
          <p className="flex items-start gap-2">
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
            {error}
          </p>
          <button
            type="button"
            onClick={() => loadPage()}
            disabled={loading}
            className="mt-3 font-semibold underline underline-offset-4 disabled:opacity-50"
          >
            Try again
          </button>
        </div>
      ) : !currentPage.loaded ? (
        <div role="status" className="flex items-center justify-center gap-2 py-12 text-sm text-zinc-500">
          <LoaderCircle className="h-4 w-4 animate-spin" />
          Loading {filter === 'REEL' ? 'Reels' : 'Posts'}…
        </div>
      ) : currentPage.items.length === 0 ? (
        <EmptyState
          title={`No ${filter === 'REEL' ? 'Reels' : 'Posts'} found`}
          description="This Instagram account has no content of this type available right now."
          icon={filter === 'REEL' ? Clapperboard : ImageIcon}
        />
      ) : (
        <>
          <div className="relative">
            <button
              type="button"
              onClick={() => scrollCarousel(-1)}
              aria-label="Scroll content left"
              className="absolute left-2 top-1/2 z-10 hidden -translate-y-1/2 rounded-full border border-zinc-200 bg-white/95 p-2 text-zinc-700 shadow-md hover:bg-white sm:flex"
            >
              <ChevronLeft className="h-4 w-4" />
            </button>
            <div
              ref={carouselRef}
              className="flex snap-x snap-mandatory gap-3 overflow-x-auto scroll-smooth pb-3 sm:gap-4 sm:px-2"
            >
              {currentPage.items.map((item) => {
                const selected = selectedIds.includes(item.id)
                const mediaIsFailed = failedImages.has(item.id)
                const isReel = item.contentType === 'REEL'
                return (
                  <article
                    key={item.id}
                    className={`w-[220px] shrink-0 snap-start overflow-hidden rounded-2xl border bg-white transition sm:w-[250px] lg:w-[280px] ${
                      selected
                        ? 'border-emerald-600 ring-2 ring-emerald-600/20'
                        : 'border-zinc-200 hover:border-zinc-300'
                    }`}
                  >
                    <div className="relative aspect-[4/5] overflow-hidden bg-zinc-100">
                      {!mediaIsFailed ? (
                        <img
                          src={getInstagramThumbnailUrl(accountId, item.id)}
                          alt={item.caption?.trim() || `${isReel ? 'Reel' : 'Post'} by @${item.username || 'Instagram account'}`}
                          loading="lazy"
                          className="h-full w-full object-cover"
                          onError={() => setFailedImages((current) => new Set(current).add(item.id))}
                        />
                      ) : (
                        <div className="flex h-full flex-col items-center justify-center gap-2 px-4 text-center text-xs text-zinc-500">
                          <ImageIcon className="h-6 w-6" />
                          Thumbnail unavailable
                        </div>
                      )}
                      <span className="absolute left-3 top-3 inline-flex items-center gap-1.5 rounded-full bg-white/95 px-2.5 py-1.5 text-[11px] font-semibold text-zinc-800 shadow-sm">
                        {isReel ? <Clapperboard className="h-3.5 w-3.5" /> : <ImageIcon className="h-3.5 w-3.5" />}
                        {isReel ? 'Reel' : 'Post'}
                      </span>
                      {isReel && (
                        <span className="absolute bottom-3 right-3 flex h-8 w-8 items-center justify-center rounded-full bg-black/55 text-white">
                          <Play className="h-4 w-4 fill-current" />
                        </span>
                      )}
                      <button
                        type="button"
                        onClick={() => onToggleSelection(item.id)}
                        aria-pressed={selected}
                        aria-label={`${selected ? 'Deselect' : 'Select'} ${isReel ? 'Reel' : 'Post'} ${item.caption?.trim() || item.id}`}
                        className={`absolute right-3 top-3 flex h-8 w-8 items-center justify-center rounded-full shadow-sm transition ${
                          selected
                            ? 'bg-emerald-700 text-white'
                            : 'border border-zinc-200 bg-white/95 text-zinc-700 hover:bg-white'
                        }`}
                      >
                        {selected ? <Check className="h-4 w-4" /> : <span className="h-3.5 w-3.5 rounded-full border border-current" />}
                      </button>
                    </div>
                    <div className="p-3.5">
                      <p className="mb-1 text-[11px] font-semibold text-zinc-500">
                        @{item.username || 'Instagram account'}
                      </p>
                      <p className="min-h-10 overflow-hidden text-xs leading-5 text-zinc-700">
                        {item.caption?.trim() || 'No caption'}
                      </p>
                    </div>
                  </article>
                )
              })}
            </div>
            <button
              type="button"
              onClick={() => scrollCarousel(1)}
              aria-label="Scroll content right"
              className="absolute right-2 top-1/2 z-10 hidden -translate-y-1/2 rounded-full border border-zinc-200 bg-white/95 p-2 text-zinc-700 shadow-md hover:bg-white sm:flex"
            >
              <ChevronRight className="h-4 w-4" />
            </button>
          </div>
          {currentPage.hasNext && (
            <div className="mt-2 text-center">
              <SecondaryButton
                onClick={() => loadPage({ after: currentPage.nextCursor })}
                disabled={loading}
              >
                {loading && <LoaderCircle className="h-4 w-4 animate-spin" />}
                {loading ? 'Loading…' : 'Load more'}
              </SecondaryButton>
            </div>
          )}
        </>
      )}
    </Panel>
  )
}
