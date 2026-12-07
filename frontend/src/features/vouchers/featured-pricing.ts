import { formatCurrency } from '../../lib/format.ts'
import type { PublicVoucherResponse, VoucherScopeRef } from '../../types/voucher.ts'

export interface BookPricingTarget {
  id: string
  price: number
  category?: { id: string } | null
  author?: { id: string } | null
}

export interface FeaturedBookPricing {
  /** Mã giảm giá đang áp dụng để tính giá hiển thị. */
  voucherCode: string
  /** % danh nghĩa của voucher (VD: 50 cho mã 50%). */
  nominalPercent: number
  /** % giảm thực tế trên cuốn sách này sau khi xét trần maxDiscount. */
  effectivePercent: number
  /** Nhãn badge gắn lên thẻ sách (VD: "-15%"). */
  badgeLabel: string
  /** Số tiền được giảm (VND) khi mua 1 cuốn này. */
  discountAmount: number
  /** Giá sau giảm khi mua 1 cuốn này. */
  salePrice: number
  /** True nếu số tiền giảm bị giới hạn bởi maxDiscount. */
  isCapped: boolean
  /** Trần giảm tối đa của voucher (null nếu không giới hạn). */
  maxDiscount: number | null
  /** Đơn tối thiểu của voucher. */
  minOrder: number
  /** Mã có yêu cầu nhận vào ví hay không. */
  claimable: boolean
  /** Mã có chỉ áp dụng cho đơn đầu tiên hay không. */
  firstOrderOnly: boolean
  /** Mô tả ngắn điều kiện áp dụng để hiện tooltip / ghi chú chi tiết. */
  conditionNote: string | null
}

/** Kiểm tra một cuốn sách có nằm trong phạm vi áp dụng của voucher không. */
export function matchesVoucherScopes(
  book: BookPricingTarget,
  scopes?: VoucherScopeRef[] | null,
): boolean {
  if (!scopes || scopes.length === 0) return true
  return scopes.some((scope) => {
    if (scope.type === 'BOOK') return scope.targetId === book.id
    if (scope.type === 'CATEGORY') return book.category?.id === scope.targetId
    if (scope.type === 'AUTHOR') return book.author?.id === scope.targetId
    return false
  })
}

/**
 * Tính giá sau giảm dự kiến cho 1 cuốn sách dựa trên voucher ghim toàn site — đồng nhất
 * hoàn toàn với quy tắc {@code VoucherCalculator} + {@code VoucherScopeResolver} ở backend:
 * - Kiểm tra phạm vi (BOOK / CATEGORY / AUTHOR)
 * - Kiểm tra đơn tối thiểu (minOrder)
 * - Áp trần giảm tối đa (maxDiscount)
 */
export function calcFeaturedBookPricing(
  book: BookPricingTarget,
  voucher: PublicVoucherResponse | null | undefined,
): FeaturedBookPricing | null {
  if (!voucher || voucher.type !== 'PERCENT') return null
  const nominalPercent = Number(voucher.value)
  if (!(nominalPercent > 0) || !(book.price > 0)) return null
  if (!matchesVoucherScopes(book, voucher.scopes)) return null

  const minOrder = Number(voucher.minOrder ?? 0)
  if (minOrder > 0 && book.price < minOrder) return null

  const rawDiscount = Math.floor((book.price * nominalPercent) / 100)
  if (rawDiscount <= 0) return null

  const rawMax = voucher.maxDiscount != null ? Number(voucher.maxDiscount) : null
  const maxDiscount = rawMax != null && rawMax > 0 ? rawMax : null
  const isCapped = maxDiscount != null && rawDiscount > maxDiscount
  const discountAmount = Math.min(isCapped ? maxDiscount : rawDiscount, book.price)
  if (discountAmount <= 0) return null

  const salePrice = Math.max(book.price - discountAmount, 0)
  const effectivePercent = isCapped
    ? Math.floor((discountAmount * 100) / book.price)
    : Math.round(nominalPercent)
  const badgeLabel =
    effectivePercent >= 1 ? `-${effectivePercent}%` : `-${formatCurrency(discountAmount)}`

  const notes: string[] = []
  if (maxDiscount != null) {
    notes.push(`Giảm ${nominalPercent}%, tối đa ${formatCurrency(maxDiscount)}`)
  }
  if (voucher.claimable) {
    notes.push('cần nhận mã vào ví')
  }
  if (voucher.firstOrderOnly) {
    notes.push('chỉ đơn đầu tiên')
  }

  return {
    voucherCode: voucher.code,
    nominalPercent,
    effectivePercent,
    badgeLabel,
    discountAmount,
    salePrice,
    isCapped,
    maxDiscount,
    minOrder,
    claimable: Boolean(voucher.claimable),
    firstOrderOnly: Boolean(voucher.firstOrderOnly),
    conditionNote: notes.length > 0 ? `${voucher.code}: ${notes.join(' · ')}` : null,
  }
}
