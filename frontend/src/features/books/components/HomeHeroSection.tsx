import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { motion, AnimatePresence } from 'framer-motion'
import { ArrowRight, ChevronLeft, ChevronRight } from 'lucide-react'
import { ImageWithFallback } from '@/features/shared/ui/ImageWithFallback.tsx'
import {
  BANNER_GLOW,
  BANNER_SCRIM_BASE,
  BANNER_SCRIM_BOTTOM,
  BANNER_SCRIM_CENTER,
  BANNER_SCRIM_LEFT,
  bannerLayoutOf,
  bannerToneBg,
  isExternalHref,
} from '@/lib/banner.ts'
import { cn } from '@/lib/utils.ts'
import { trackBannerClick, trackBannerView } from '@/lib/banner-tracking.ts'
import type { BannerResponse } from '@/types/banner.ts'
import type { BookListResponse } from '@/types/catalog.ts'
import type { HomepageSection } from '@/types/cms.ts'

interface HeroSlide {
  id: string
  eyebrow?: string | null
  title: string
  description?: string | null
  ctaLabel?: string | null
  ctaHref?: string | null
  /** Màu nền phẳng của banner — retail-style, không gradient/glow. */
  tone: string
  layout: 'SPLIT' | 'CENTER' | 'IMAGE'
  imageUrl?: string | null
  videoUrl?: string | null
  isVideoMuted?: boolean
}

interface HomeHeroSectionProps {
  /** Khối HERO do admin cấu hình ở "Khối trang chủ" (tiêu đề/mô tả tuỳ chọn). */
  section: HomepageSection
  /** Banner đang hiển thị từ admin (đã lọc vị trí trong trang chủ). */
  banners: BannerResponse[]
  /** Sách thật (mới nhất) ghép vào banner để trông như chiến dịch có thật. */
  books: BookListResponse[]
}

const CTA_CLASS =
  'mt-1 inline-flex w-fit items-center gap-1.5 rounded-lg bg-white dark:bg-slate-900 px-3.5 py-2 text-xs font-bold text-slate-900 dark:text-slate-100 shadow-xs transition-colors hover:bg-slate-100 dark:bg-slate-900 sm:text-sm'

/**
 * Hero trang chủ phong cách retail: banner quản trị dựng từ dữ liệu thật
 * (GET /api/banners, vị trí HERO) + banner SIDE bên phải. Admin chưa cấu hình
 * HERO thì ẩn khối — không còn slide dựng sẵn trong code.
 *
 * Khớp với form quản trị: tiêu đề/mô tả/nút LUÔN hiển thị (kể cả khi có ảnh,
 * nổi trên lớp phủ tối theo bố cục admin chọn) — trước đây có ảnh là mất hết chữ.
 */
export function HomeHeroSection({ section, banners, books }: HomeHeroSectionProps) {
  const [index, setIndex] = useState(0)
  const [paused, setPaused] = useState(false)
  const touchStartX = useRef<number | null>(null)

  const heroBanners = banners.filter((b) => b.position === 'HERO')
  const slides: HeroSlide[] = heroBanners.map((b) => ({
    id: b.id,
    eyebrow: b.eyebrow,
    title: b.title,
    description: b.description,
    ctaLabel: b.ctaLabel,
    ctaHref: b.ctaHref,
    tone: bannerToneBg(b.tone),
    layout: bannerLayoutOf(b),
    imageUrl: b.imageUrl,
    videoUrl: b.videoUrl,
    isVideoMuted: b.isVideoMuted,
  }))

  const sideBanners = banners.filter((b) => b.position === 'SIDE').slice(0, 2)

  const safeIndex = slides.length > 0 ? index % slides.length : 0
  const current = slides[safeIndex]

  useEffect(() => {
    if (paused || slides.length <= 1) return
    const timer = window.setInterval(() => setIndex((i) => (i + 1) % slides.length), 6000)
    return () => window.clearInterval(timer)
  }, [paused, slides.length])

  // Analytics (V78): đếm lượt hiển thị từng slide khi nó lên màn hình (1 lần/phiên).
  const currentId = current?.id
  useEffect(() => {
    if (currentId) trackBannerView(currentId)
  }, [currentId])

  // Analytics (V78): các thẻ SIDE bên phải cũng tính lượt hiển thị khi lên trang.
  const sideKey = sideBanners.map((b) => b.id).join(',')
  useEffect(() => {
    sideKey.split(',').filter(Boolean).forEach((id) => trackBannerView(id))
  }, [sideKey])

  if (slides.length === 0 && sideBanners.length === 0) return null

  const covers = books.filter((b) => b.imageUrl).slice(0, 3)
  // CENTER và IMAGE dựng chữ ở giữa; SPLIT (hoặc chưa chọn) dựng chữ bên trái.
  const centered = current?.layout === 'CENTER' || current?.layout === 'IMAGE'
  const showCovers = current && !centered && !current.imageUrl && covers.length > 0

  const renderCta = () => {
    if (!current) return null
    const href = current.ctaHref || '/books'
    if (isExternalHref(href)) {
      return (
        <a href={href} target="_blank" rel="noreferrer" className={CTA_CLASS} onClick={() => trackBannerClick(current.id)}>
          {current.ctaLabel ?? 'Xem ngay'}
          <ArrowRight className="h-3.5 w-3.5" />
        </a>
      )
    }
    return (
      <Link to={href} className={CTA_CLASS} onClick={() => trackBannerClick(current.id)}>
        {current.ctaLabel ?? 'Xem ngay'}
        <ArrowRight className="h-3.5 w-3.5" />
      </Link>
    )
  }

  const renderSideLink = (banner: BannerResponse, children: React.ReactNode, className: string) =>
    isExternalHref(banner.ctaHref) ? (
      <a
        href={banner.ctaHref ?? '/books'}
        target="_blank"
        rel="noreferrer"
        className={className}
        onClick={() => trackBannerClick(banner.id)}
      >
        {children}
      </a>
    ) : (
      <Link to={banner.ctaHref || '/books'} className={className} onClick={() => trackBannerClick(banner.id)}>
        {children}
      </Link>
    )

  const onTouchStart = (event: React.TouchEvent) => {
    touchStartX.current = event.touches[0]?.clientX ?? null
  }
  const onTouchEnd = (event: React.TouchEvent) => {
    const start = touchStartX.current
    touchStartX.current = null
    if (start == null || slides.length <= 1) return
    const delta = event.changedTouches[0]?.clientX ?? start
    if (Math.abs(delta - start) < 40) return
    setIndex((i) => (delta < start ? (i + 1) % slides.length : (i - 1 + slides.length) % slides.length))
  }
  const onKeyDown = (event: React.KeyboardEvent) => {
    if (slides.length <= 1) return
    if (event.key === 'ArrowLeft') setIndex((i) => (i - 1 + slides.length) % slides.length)
    if (event.key === 'ArrowRight') setIndex((i) => (i + 1) % slides.length)
  }

  return (
    <>
      {section.showTitle !== false && section.title && (
        <div className="border-b border-border/60 pb-3">
          <h2 className="text-lg font-extrabold tracking-tight text-foreground sm:text-xl">
            {section.title}
          </h2>
          {section.subtitle && (
            <p className="mt-0.5 text-xs text-muted-foreground">{section.subtitle}</p>
          )}
        </div>
      )}
      <section className="grid gap-2 lg:grid-cols-[minmax(0,1fr)_18rem] xl:grid-cols-[minmax(0,1fr)_20rem]">
        {/* Banner chính */}
        <div
          className="group relative w-full aspect-[2.5/1] overflow-hidden rounded-xl border border-border/70 bg-card"
          onMouseEnter={() => setPaused(true)}
          onMouseLeave={() => setPaused(false)}
          onTouchStart={onTouchStart}
          onTouchEnd={onTouchEnd}
          onKeyDown={onKeyDown}
          tabIndex={slides.length > 1 ? 0 : undefined}
          role={slides.length > 1 ? 'region' : undefined}
          aria-label={slides.length > 1 ? 'Banner khuyến mãi' : undefined}
        >
        {slides.length === 0 ? (
          <div className="flex h-full items-center justify-center p-6 text-sm text-muted-foreground">
            Chưa có banner nào được bật.
          </div>
        ) : (
          <>
            {slides.map((slide, i) => (
              <div
                key={slide.id}
                aria-hidden={i !== safeIndex}
                className={cn(
                  'absolute inset-0 transition-opacity duration-500',
                  slide.tone,
                  i === safeIndex ? 'opacity-100' : 'pointer-events-none opacity-0',
                )}
              >
                {slide.videoUrl ? (
                  <video
                    src={slide.videoUrl}
                    autoPlay
                    loop
                    muted={slide.isVideoMuted}
                    playsInline
                    className="absolute inset-0 h-full w-full object-cover object-center"
                  />
                ) : slide.imageUrl ? (
                  <ImageWithFallback
                    src={slide.imageUrl}
                    alt=""
                    className="absolute inset-0 h-full w-full object-cover object-center"
                  />
                ) : (
                  <div className={cn('absolute inset-0', BANNER_GLOW)} />
                )}
              </div>
            ))}

            <AnimatePresence mode="wait">
              {current && (
                <motion.div
                  key={current.id}
                  initial={{ opacity: 0, y: 12 }}
                  animate={{ opacity: 1, y: 0 }}
                  exit={{ opacity: 0, y: -8 }}
                  transition={{ duration: 0.3, ease: 'easeOut' }}
                  className={cn("absolute inset-0 z-10", (!current.title && !current.eyebrow && !current.description) && "pointer-events-none")}
                >
                  {(current.imageUrl || current.videoUrl) && !(!current.title && !current.eyebrow && !current.description) && (
                    <div
                      className={cn(
                        'absolute inset-0',
                        centered ? BANNER_SCRIM_CENTER : BANNER_SCRIM_LEFT,
                      )}
                    />
                  )}
                  
                  {!(!current.title && !current.eyebrow && !current.description) && (
                    <div
                      className={cn(
                        'relative flex h-full flex-col justify-center gap-2 p-5 text-white sm:gap-2.5 sm:p-8 pointer-events-auto',
                        centered ? 'mx-auto w-full max-w-2xl items-center text-center' : 'max-w-[62%]',
                      )}
                    >
                      {current.eyebrow && (
                        <span className="text-[10px] font-bold uppercase tracking-wider opacity-90 sm:text-xs">
                          {current.eyebrow}
                        </span>
                      )}
                      {current.title && (
                        <h2 className="text-lg font-extrabold leading-tight sm:text-2xl lg:text-3xl">
                          {current.title}
                        </h2>
                      )}
                      {current.description && (
                        <p className="hidden text-xs leading-relaxed opacity-90 sm:line-clamp-2 sm:text-sm">
                          {current.description}
                        </p>
                      )}
                      {renderCta()}
                    </div>
                  )}

                  {current.ctaHref && (!current.title && !current.eyebrow && !current.description) && (
                    isExternalHref(current.ctaHref) ? (
                      <a href={current.ctaHref} target="_blank" rel="noreferrer" className="absolute inset-0 z-20 pointer-events-auto" aria-label="Xem ngay" onClick={() => trackBannerClick(current.id)} />
                    ) : (
                      <Link to={current.ctaHref} className="absolute inset-0 z-20 pointer-events-auto" aria-label="Xem ngay" onClick={() => trackBannerClick(current.id)} />
                    )
                  )}

                  {!centered && showCovers && !(!current.title && !current.eyebrow && !current.description) && (
                    <div className="absolute inset-y-0 right-4 hidden items-center gap-2 sm:flex lg:right-8 lg:gap-3 pointer-events-auto">
                      {covers.map((book, i) => (
                        <Link
                          key={book.id}
                          to={`/books/${book.slug || book.id}`}
                          className={cn(
                            'block w-20 overflow-hidden rounded-md border border-white/40 bg-white/10 shadow-xl transition-transform hover:-translate-y-1 lg:w-28',
                            i === 0 && '-rotate-3',
                            i === 1 && 'rotate-2',
                            i === 2 && '-rotate-1',
                          )}
                        >
                          <ImageWithFallback
                            src={book.imageUrl}
                            alt={book.title}
                            className="aspect-[3/4] w-full object-cover"
                          />
                        </Link>
                      ))}
                    </div>
                  )}
                </motion.div>
              )}
            </AnimatePresence>

            {slides.length > 1 && (
              <>
                <button
                  type="button"
                  onClick={() => setIndex((i) => (i - 1 + slides.length) % slides.length)}
                  aria-label="Banner trước"
                  className="absolute left-2 top-1/2 z-20 flex h-8 w-8 -translate-y-1/2 items-center justify-center rounded-full bg-white/85 text-slate-700 dark:text-slate-300 shadow-xs transition-opacity opacity-70 sm:opacity-0 sm:group-hover:opacity-100 sm:focus-visible:opacity-100"
                >
                  <ChevronLeft className="h-4 w-4" />
                </button>
                <button
                  type="button"
                  onClick={() => setIndex((i) => (i + 1) % slides.length)}
                  aria-label="Banner tiếp theo"
                  className="absolute right-2 top-1/2 z-20 flex h-8 w-8 -translate-y-1/2 items-center justify-center rounded-full bg-white/85 text-slate-700 dark:text-slate-300 shadow-xs transition-opacity opacity-70 sm:opacity-0 sm:group-hover:opacity-100 sm:focus-visible:opacity-100"
                >
                  <ChevronRight className="h-4 w-4" />
                </button>
                <div className="absolute bottom-3.5 left-5 z-20 flex gap-1.5 sm:left-8">
                  {slides.map((slide, i) => (
                    <button
                      key={slide.id}
                      type="button"
                      onClick={() => setIndex(i)}
                      aria-label={`Xem banner ${i + 1}`}
                      className={cn(
                        'h-1.5 rounded-full transition-all',
                        i === safeIndex ? 'w-5 bg-white dark:bg-slate-900' : 'w-1.5 bg-white/50 hover:bg-white/80',
                      )}
                    />
                  ))}
                </div>
              </>
            )}
          </>
        )}
      </div>

      {/* Banner SIDE bên phải — admin quản lý; chưa cấu hình thì ẩn cột */}
      <div className={cn('grid grid-cols-2 gap-2 lg:grid-cols-1', sideBanners.length === 0 && 'hidden lg:grid')}>
        {sideBanners.map((banner) => {
          const isImageOnly = !banner.title && !banner.eyebrow && !banner.description;
          const text = isImageOnly ? null : (
            <>
              <div className="relative min-w-0">
                {banner.eyebrow && (
                  <span className="text-[10px] font-bold uppercase tracking-wider opacity-90">
                    {banner.eyebrow}
                  </span>
                )}
                {banner.title && <p className="mt-1 text-sm font-bold leading-snug">{banner.title}</p>}
                {banner.description && (
                  <p className="mt-0.5 line-clamp-2 text-xs opacity-90">{banner.description}</p>
                )}
              </div>
              <span className="relative mt-3 inline-flex w-fit items-center gap-1 text-xs font-bold">
                {banner.ctaLabel ?? 'Xem ngay'}
                <ArrowRight className="h-3.5 w-3.5" />
              </span>
            </>
          )

          return renderSideLink(
            banner,
            banner.videoUrl ? (
              <>
                <video
                  src={banner.videoUrl}
                  autoPlay
                  loop
                  muted={banner.isVideoMuted}
                  playsInline
                  className="absolute inset-0 h-full w-full object-cover object-center transition-transform duration-500 group-hover:scale-105"
                />
                {!isImageOnly && (
                  <>
                    <div className={cn('absolute inset-0', BANNER_SCRIM_BASE)} />
                    <div className={cn('absolute inset-0', BANNER_SCRIM_BOTTOM)} />
                    <div className="relative flex h-full flex-col justify-end p-4 text-white">{text}</div>
                  </>
                )}
              </>
            ) : banner.imageUrl ? (
              <>
                <ImageWithFallback
                  src={banner.imageUrl}
                  alt={banner.title || ''}
                  className="absolute inset-0 h-full w-full object-cover object-center transition-transform duration-500 group-hover:scale-105"
                />
                {!isImageOnly && (
                  <>
                    <div className={cn('absolute inset-0', BANNER_SCRIM_BASE)} />
                    <div className={cn('absolute inset-0', BANNER_SCRIM_BOTTOM)} />
                    <div className="relative flex h-full flex-col justify-end p-4 text-white">{text}</div>
                  </>
                )}
              </>
            ) : (
              <>
                <div className={cn('absolute inset-0', BANNER_GLOW)} />
                <div className="relative flex h-full flex-col justify-between p-4 text-white">
                  {text}
                </div>
              </>
            ),
            cn(
              'group/card relative flex h-full min-h-[144px] flex-col overflow-hidden rounded-xl text-white transition-all duration-200 hover:-translate-y-0.5 hover:shadow-md lg:min-h-[174px]',
              bannerToneBg(banner.tone),
            ),
          )
        })}
      </div>
      </section>
    </>
  )
}