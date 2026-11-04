import { useQuery } from '@tanstack/react-query'
import { vouchersApi } from '@/api/vouchers.ts'
import { queryKeys } from '@/lib/query-keys.ts'

export interface FeaturedSale {
  /** % giảm của voucher ghim (PERCENT). */
  percent: number
  /** Đơn tối thiểu để voucher được áp dụng. */
  minOrder: number
}

/**
 * % giảm của voucher ghim toàn site đang phát hành — nguồn badge "-X%" trên
 * mọi card sách. Chỉ trả về khi loại PERCENT và % > 0; cùng khoá cache với
 * Flash Sale nên chỉ một request cho cả trang.
 */
export function useFeaturedSale(): FeaturedSale | null {
  const { data } = useQuery({
    queryKey: queryKeys.featuredVouchers,
    queryFn: () => vouchersApi.getFeatured(),
    staleTime: 5 * 60_000,
    retry: false,
  })

  const voucher = data?.[0]
  if (!voucher || voucher.type !== 'PERCENT') return null
  const percent = Number(voucher.value)
  if (!(percent > 0)) return null
  return { percent, minOrder: Number(voucher.minOrder ?? 0) }
}
