import { useEffect } from 'react'
import { Link } from 'react-router-dom'
import { ArrowRight } from 'lucide-react'
import { ImageWithFallback } from '@/features/shared/ui/ImageWithFallback.tsx'
import {
  BANNER_GLOW,
  BANNER_SCRIM_BASE,
  BANNER_SCRIM_CENTER,
  bannerLayoutOf,
  bannerToneBg,
  isExternalHref,
} from '@/lib/banner.ts'
import { cn } from '@/lib/utils.ts'
import { trackBannerClick, trackBannerView } from '@/lib/banner-tracking.ts'
import type { BannerResponse } from '@/types/banner.ts'
import type { HomepageSection } from '@/types/cms.ts'

interface HomeAdBannersProps {
  /** Khối WIDE_BANNERS do admin cấu hình (tiêu đề/mô tả tuỳ chọn). */
  section: HomepageSection
  /** Banner đang hiển thị — chỉ giữ vị trí WIDE. */
  banners: BannerResponse[]
}

/**
 * Dải banner ngang (vị trí WIDE) — admin quản lý. Có ảnh thì ảnh làm NỀN phủ
 * tối + chữ nổi trên ảnh; không ảnh thì gradient màu hiện đại + ánh sáng nhẹ.
 * Tiêu đề/mô tả/nút LUÔN hiển thị đúng như form quản trị (trước đây có ảnh là
 * mất hết chữ). Không có banner đang bật → ẩn cả section.
 */
export function HomeAdBanners({ section, banners }: HomeAdBannersProps) {
  const wide = banners.filter((b) => b.position === 'WIDE').slice(0, 4)

  // Analytics (V78): đếm lượt hiển thị dải WIDE khi lên trang (1 lần/phiên).
  const wideKey = wide.map((b) => b.id).join(',')
  useEffect(() => {
    wideKey.split(',').filter(Boolean).forEach((id) => trackBannerView(id))
  }, [wideKey])

  if (wide.length === 0) return null

  const header =
    section.showTitle !== false && section.title ? (
      <div className="border-b border-border/60 pb-3">
        <h2 className="text-lg font-extrabold tracking-tight text-foreground sm:text-xl">
          {section.title}
        </h2>
        {section.subtitle && (
          <p className="mt-0.5 text-xs text-muted-foreground">{section.subtitle}</p>
        )}
      </div>
    ) : null

  return (
    <>
      {header}
      <section className="grid grid-cols-1 gap-2 sm:grid-cols-2">
        {wide.map((banner) => {
          const external = isExternalHref(banner.ctaHref)
          const layout = bannerLayoutOf(banner)

          const className = cn(
            'group relative flex w-full aspect-[8/1] items-center overflow-hidden rounded-xl p-5 text-white transition-all duration-200 hover:-translate-y-0.5 hover:shadow-md sm:p-6',
            bannerToneBg(banner.tone),
          )

          const isImageOnly = !banner.title && !banner.eyebrow && !banner.description;
          const content = (
            <>
              {banner.videoUrl ? (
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
                    <div
                      className={cn(
                        'absolute inset-0',
                        layout === 'CENTER' ? BANNER_SCRIM_CENTER : BANNER_SCRIM_BASE,
                      )}
                    />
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
                    <div
                      className={cn(
                        'absolute inset-0',
                        layout === 'CENTER' ? BANNER_SCRIM_CENTER : BANNER_SCRIM_BASE,
                      )}
                    />
                  )}
                </>
              ) : (
                <div className={cn('absolute inset-0', BANNER_GLOW)} />
              )}

              {!isImageOnly && (
                <div
                  className={cn(
                    'relative min-w-0 flex-1',
                    layout === 'CENTER' && 'text-center',
                  )}
                >
                  {banner.eyebrow && (
                    <p className="text-xs font-bold uppercase tracking-wider opacity-90">
                      {banner.eyebrow}
                    </p>
                  )}
                  {banner.title && (
                    <p className="mt-0.5 line-clamp-1 text-base font-extrabold sm:text-lg lg:text-xl">
                      {banner.title}
                    </p>
                  )}
                  {banner.description && (
                    <p className="mt-1 line-clamp-2 text-sm opacity-90 sm:text-base">
                      {banner.description}
                    </p>
                  )}
                  <span
                    className={cn(
                      'mt-3 inline-flex w-fit items-center gap-1.5 rounded-lg bg-white/15 px-3 py-1.5 text-sm font-bold transition-colors group-hover:bg-white/25',
                      layout === 'CENTER' && 'mx-auto',
                    )}
                  >
                    {banner.ctaLabel ?? 'Xem ngay'}
                    <ArrowRight className="h-4 w-4" />
                  </span>
                </div>
              )}
            </>
          )

          return external ? (
            <a
              key={banner.id}
              href={banner.ctaHref ?? '/books'}
              target="_blank"
              rel="noreferrer"
              className={className}
              onClick={() => trackBannerClick(banner.id)}
            >
              {content}
            </a>
          ) : (
            <Link
              key={banner.id}
              to={banner.ctaHref || '/books'}
              className={className}
              onClick={() => trackBannerClick(banner.id)}
            >
              {content}
            </Link>
          )
        })}
      </section>
    </>
  )
}
