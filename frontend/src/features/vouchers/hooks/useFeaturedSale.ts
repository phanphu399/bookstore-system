import { useQuery } from '@tanstack/react-query'
import { vouchersApi } from '@/api/vouchers.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import type { PublicVoucherResponse } from '@/types/voucher.ts'

export interface FeaturedSale {
  /** % giảm của voucher ghim (PERCENT). */
  percent: number
  /** Đơn tối thiểu để voucher được áp dụng. */
  minOrder: number
  /** Trần giảm tối đa (null nếu không giới hạn). */
  maxDiscount: number | null
}

/**
 * Voucher ghim toàn site đầu tiên đang hoạt động — nguồn dùng chung cho Flash Sale,
 * badge/giá giảm trên BookCard, QuickViewModal, BookDetailPage và auto-apply khách vãng lai.
 */
export function useFeaturedVoucher(): PublicVoucherResponse | null {
  const { data } = useQuery({
    queryKey: queryKeys.featuredVouchers,
    queryFn: () => vouchersApi.getFeatured(),
    staleTime: 5 * 60_000,
    retry: false,
  })
  return data?.[0] ?? null
}

/**
 * % giảm của voucher ghim toàn site đang phát hành — chỉ trả về khi loại PERCENT
 * và % > 0. Dùng chung khoá cache với {@link useFeaturedVoucher}.
 */
export function useFeaturedSale(): FeaturedSale | null {
  const voucher = useFeaturedVoucher()
  if (!voucher || voucher.type !== 'PERCENT') return null
  const percent = Number(voucher.value)
  if (!(percent > 0)) return null
  const maxDiscount =
    voucher.maxDiscount != null && Number(voucher.maxDiscount) > 0
      ? Number(voucher.maxDiscount)
      : null
  return { percent, minOrder: Number(voucher.minOrder ?? 0), maxDiscount }
}
