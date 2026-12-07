import { useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { ArrowRight, Flame } from 'lucide-react'
import { booksApi } from '@/api/books.ts'
import type { BookBrowseQuery } from '@/types/catalog.ts'
import type { FlashSaleCampaign, HomepageSection } from '@/types/cms.ts'
import { useFeaturedVoucher } from '@/features/vouchers/hooks/useFeaturedSale.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { formatCurrency, parseServerDateTime } from '@/lib/format.ts'
import { parseBrowseQuery } from '@/lib/cms.ts'
import { BookCard } from '@/features/shared/components/BookCard.tsx'

interface FlashSaleSectionProps {
  /** Khối trang chủ (tiêu đề/mô tả/link/bộ lọc) do admin quản lý. */
  section?: HomepageSection
  /** Chiến dịch Flash Sale đang hiệu lực do admin quản lý. */
  campaign: FlashSaleCampaign | null
}

const DEFAULT_QUERY: BookBrowseQuery = { size: 6, sort: 'price_asc', page: 1, available: true }

/**
 * Mốc kết thúc khung giờ Flash Sale trong ngày (12:00 / 18:00 / 23:59).
 * Dùng khi admin chưa cấu hình `end_at` cho chiến dịch — giống quy ước khung
 * giờ vàng của các sàn thương mại điện tử, đồng hồ luôn có mốc đếm.
 */
function getSlotEndTime(): number {
  const now = new Date()
  const target = new Date(now)
  const hour = now.getHours()
  if (hour < 12) target.setHours(12, 0, 0, 0)
  else if (hour < 18) target.setHours(18, 0, 0, 0)
  else target.setHours(23, 59, 59, 999)
  return target.getTime()
}

function useCountdown(targetIso: string | null) {
  const [now, setNow] = useState(() => Date.now())

  useEffect(() => {
    const timer = window.setInterval(() => setNow(Date.now()), 1000)
    return () => window.clearInterval(timer)
  }, [])

  return useMemo(() => {
    // Backend trả `endAt` dạng LocalDateTime theo UTC (không kèm offset) — nếu đọc bằng
    // new Date() thường thì đồng hồ sẽ đếm ngược lệch 7 giờ so với khung giờ admin đặt.
    let target = parseServerDateTime(targetIso)?.getTime() ?? getSlotEndTime()
    if (Number.isNaN(target) || target <= now) target = getSlotEndTime()
    const diff = Math.max(target - now, 0)
    return {
      hours: Math.floor(diff / 3_600_000),
      minutes: Math.floor((diff / 60_000) % 60),
      seconds: Math.floor((diff / 1000) % 60),
    }
  }, [now, targetIso])
}

/** Ô số đếm ngược kiểu sàn TMĐT: nền đen chữ trắng, luôn 2 chữ số. */
function CountdownBox({ value }: { value: string }) {
  return (
    <span className="flex h-7 min-w-[28px] items-center justify-center rounded-sm bg-black px-1.5 text-base font-bold tabular-nums text-white">
      {value}
    </span>
  )
}

/**
 * Khối Flash Sale kiểu retail: nhãn FLASH SALE + tên chương trình + tỉ lệ giảm
 * ở góc trái, đồng hồ đếm ngược (theo khung giờ chiến dịch do admin cấu hình)
 * và hàng sản phẩm cuộn ngang (mỗi màn hình thấy ~2/3/4/6 card, card thừa
 * lướt trái/phải trên cả mobile lẫn desktop). Không hiển thị mã voucher ở header
 * — khách bấm vào sách nào thì voucher ghim đó tự áp ở checkout. Không có
 * chiến dịch đang hiệu lực → ẩn cả khối (không tự bịa khung giờ).
 */
export function FlashSaleSection({ section, campaign }: FlashSaleSectionProps) {
  const query = parseBrowseQuery(section?.queryConfig, DEFAULT_QUERY)
  const { data: page, isLoading } = useQuery({
    queryKey: queryKeys.books(query),
    queryFn: () => booksApi.browse(query),
    staleTime: 5 * 60_000,
    enabled: !!campaign,
  })
  const books = page?.items ?? []

  const voucher = useFeaturedVoucher()
  const salePercent = voucher?.type === 'PERCENT' ? Number(voucher.value) : null
  const maxDiscount =
    voucher?.maxDiscount != null && Number(voucher.maxDiscount) > 0
      ? Number(voucher.maxDiscount)
      : null
  const countdown = useCountdown(campaign?.endAt ?? null)
  const pad = (n: number) => String(n).padStart(2, '0')

  if (!campaign) return null

  const title = section?.title || campaign.name || 'Flash Sale'
  const href = section?.href || '/books?sort=price_asc'

  return (
    <section className="overflow-hidden rounded-xl bg-card border border-border shadow-sm">
      {/* Header kiểu sàn TMĐT có hiệu ứng động ấn tượng */}
      <div className="relative overflow-hidden bg-gradient-to-r from-rose-600 via-rose-500 to-orange-500 px-5 py-4 sm:px-6 sm:py-5 animate-gradient-x">
        {/* Hiệu ứng tia sáng quét qua màn hình (Shine sweep effect) */}
        <div className="absolute inset-0 z-0 bg-[linear-gradient(110deg,transparent_25%,rgba(255,255,255,0.4)_50%,transparent_75%)] w-[200%] animate-shine" />

        <div className="relative z-10 flex flex-wrap items-center justify-between gap-4">
          <div className="flex flex-wrap items-center gap-x-6 gap-y-3">
            {/* Trái: icon lửa + tên chương trình + tỉ lệ sale */}
            <div className="flex items-center gap-2 drop-shadow-sm">
              <Flame className="h-8 w-8 fill-amber-300 text-amber-300 animate-pulse" />
              <span className="text-2xl font-black uppercase italic tracking-wider text-white md:text-3xl">
                {title}
              </span>
              {voucher && (
                <span className="ml-1.5 rounded bg-yellow-400 px-2 py-1 text-xs font-bold tracking-wide text-rose-700 shadow-sm sm:text-sm">
                  {salePercent != null && salePercent > 0
                    ? maxDiscount != null
                      ? `GIẢM TỚI ${salePercent}% (TỐI ĐA ${formatCurrency(maxDiscount)})`
                      : `GIẢM TỚI ${salePercent}%`
                    : (voucher.featuredLabel || voucher.valueLabel)?.toUpperCase()}
                </span>
              )}
            </div>

            {/* Đồng hồ đếm ngược */}
            {countdown && (
              <div className="flex items-center gap-2.5">
                <span className="text-sm font-semibold uppercase text-white/95">
                  {section?.subtitle || 'Kết thúc trong'}
                </span>
                <div className="flex items-center gap-1.5">
                  <CountdownBox value={pad(countdown.hours)} />
                  <span className="text-base font-bold text-white">:</span>
                  <CountdownBox value={pad(countdown.minutes)} />
                  <span className="text-base font-bold text-white">:</span>
                  <CountdownBox value={pad(countdown.seconds)} />
                </div>
              </div>
            )}
          </div>

          {/* Bên phải: nút xem tất cả tinh gọn */}
          <div className="ml-auto sm:ml-0">
            <Link
              to={href}
              className="group flex items-center gap-1.5 rounded-full bg-white/20 px-4 py-1.5 text-sm font-bold text-white backdrop-blur-sm transition-all hover:bg-white dark:bg-slate-900 hover:text-rose-600 sm:text-base"
            >
              Xem tất cả
              <ArrowRight className="h-4 w-4 transition-transform group-hover:translate-x-0.5 sm:h-5 sm:w-5" />
            </Link>
          </div>
        </div>
      </div>

      <div className="p-4">
        {isLoading ? (
          <div className="flex snap-x gap-3 overflow-x-auto no-scrollbar sm:gap-3.5">
            {Array.from({ length: 5 }).map((_, i) => (
              <div
                key={i}
                className="h-[250px] w-[45%] shrink-0 animate-pulse rounded-xl border border-border/60 bg-muted/40 sm:w-[31%] md:w-[23%] xl:w-[19%]"
              />
            ))}
          </div>
        ) : books.length === 0 ? (
          <p className="py-8 text-center text-sm text-muted-foreground">
            Chưa có sách trong đợt khuyến mãi này.
          </p>
        ) : (
          <div className="flex snap-x gap-3 overflow-x-auto no-scrollbar sm:gap-3.5">
            {books.map((book) => (
              <BookCard
                key={book.id}
                book={book}
                className="w-[45%] shrink-0 snap-start sm:w-[31%] md:w-[23%] xl:w-[19%]"
              />
            ))}
          </div>
        )}
      </div>
    </section>
  )
}