import { parseServerDateTime } from '@/lib/format.ts'
import type { VoucherResponse, VoucherScopeType, VoucherStatus, VoucherType } from '@/types/voucher.ts'

/** Metadata trạng thái voucher dùng chung cho badge và filter. */
export const VOUCHER_STATUS_META: Record<VoucherStatus, { label: string; dot: string }> = {
  ACTIVE: { label: 'Đang chạy', dot: 'bg-emerald-500' },
  SCHEDULED: { label: 'Chờ bắt đầu', dot: 'bg-blue-500' },
  PAUSED: { label: 'Tạm dừng', dot: 'bg-amber-500' },
  EXPIRED: { label: 'Đã hết hạn', dot: 'bg-muted-foreground' },
  EXHAUSTED: { label: 'Đã dùng hết', dot: 'bg-rose-500' },
}

export const VOUCHER_TYPE_META: Record<VoucherType, { label: string; short: string; className: string }> = {
  PERCENT: { label: 'Giảm theo %', short: '%', className: 'bg-blue-500/10 text-blue-600 border-blue-500/20' },
  FIXED: { label: 'Số tiền cố định', short: 'VND', className: 'bg-purple-500/10 text-purple-600 border-purple-500/20' },
  FREE_SHIPPING: { label: 'Miễn phí vận chuyển', short: 'SHIP', className: 'bg-teal-500/10 text-teal-600 border-teal-500/20' },
  TIERED: { label: 'Giảm theo bậc', short: 'TIER', className: 'bg-amber-500/10 text-amber-700 border-amber-500/20' },
  BUY_X_GET_Y: { label: 'Mua X giảm Y%', short: 'X→Y', className: 'bg-rose-500/10 text-rose-600 border-rose-500/20' },
}

export const VOUCHER_SCOPE_TYPE_LABEL: Record<VoucherScopeType, string> = {
  CATEGORY: 'Danh mục',
  BOOK: 'Sách',
  AUTHOR: 'Tác giả',
}

export function voucherStatusMeta(status: VoucherStatus) {
  return VOUCHER_STATUS_META[status] ?? VOUCHER_STATUS_META.PAUSED
}

export function voucherTypeMeta(type: VoucherType) {
  return VOUCHER_TYPE_META[type] ?? VOUCHER_TYPE_META.PERCENT
}

export function scopeTypeLabel(type: VoucherScopeType): string {
  return VOUCHER_SCOPE_TYPE_LABEL[type]
}

/**
 * Nhãn giá trị giảm, mirror `VoucherResponse.valueLabel()` ở backend.
 * Admin list không nhận `valueLabel` từ API nên render lại tại chỗ cho nhất quán với badge công khai.
 */
export function voucherValueLabel(voucher: Pick<VoucherResponse, 'type' | 'value' | 'tiers' | 'buyXQuantity'>): string {
  switch (voucher.type) {
    case 'PERCENT':
      return `${trimNumber(voucher.value)}%`
    case 'FIXED':
      return `${trimNumber(voucher.value)} đ`
    case 'FREE_SHIPPING':
      return 'Miễn phí vận chuyển'
    case 'TIERED':
      return `Giảm theo ${voucher.tiers?.length ?? 0} bậc`
    case 'BUY_X_GET_Y':
      return `Mua ${voucher.buyXQuantity ?? 0} giảm ${trimNumber(voucher.value)}%`
  }
}

function trimNumber(value: number): string {
  return Number.isInteger(value) ? value.toLocaleString('vi-VN') : String(value)
}

/** ISO → giá trị cho `<input type="datetime-local">` theo giờ địa phương. */
export function toLocalInput(iso: string | null | undefined): string {
  if (!iso) return ''
  // Backend trả `LocalDateTime` theo UTC, không kèm offset — đọc thẳng bằng new Date()
  // sẽ ra giờ máy và lệch 7 giờ so với giờ admin đã chọn.
  const date = parseServerDateTime(iso)
  if (!date) return ''
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`
}

/** Giá trị `datetime-local` → ISO để gửi backend (luôn UTC). */
export function fromLocalInput(local: string): string {
  return new Date(local).toISOString()
}
