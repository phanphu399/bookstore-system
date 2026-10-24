/** Định dạng hiển thị dùng chung (tiền tệ VND, ngày giờ vi-VN). */

const currencyFormatter = new Intl.NumberFormat('vi-VN', {
  style: 'currency',
  currency: 'VND',
  maximumFractionDigits: 0,
})

const numberFormatter = new Intl.NumberFormat('vi-VN')

export function formatCurrency(value: number | null | undefined): string {
  if (value == null || Number.isNaN(value)) return '—'
  return currencyFormatter.format(value)
}

export function formatNumber(value: number | null | undefined): string {
  if (value == null || Number.isNaN(value)) return '—'
  return numberFormatter.format(value)
}

/**
 * Format số lượng bán ra ngắn gọn (VD: 1.2k, 250, 15k).
 */
export function formatSoldCount(sold: number | null | undefined): string {
  if (sold == null || Number.isNaN(sold)) return '0'
  if (sold >= 1000) {
    const formatted = (sold / 1000).toFixed(sold >= 10000 ? 0 : 1).replace('.0', '')
    return `${formatted}k`
  }
  return numberFormatter.format(sold)
}

/**
 * Số lượt bán của sách, luôn lấy từ API (`soldCount` tổng hợp từ order_items của các
 * đơn không huỷ). Không có số bịa: sách chưa bán trả về 0.
 */
export function getBookSoldCount(book: { soldCount?: number }): number {
  const sold = book.soldCount
  return typeof sold === 'number' && Number.isFinite(sold) ? Math.max(0, sold) : 0
}

/**
 * Parse datetime do backend trả về.
 *
 * <p>Backend lưu nhiều trường thời gian dạng `LocalDateTime` (giờ flash sale, giờ voucher…)
 * theo **UTC** — `fromLocalInput` gửi ISO có `Z` và Jackson cắt phần offset, giữ đúng chữ số
 * UTC. Chuỗi trả về vì thế không kèm múi giờ, mà `new Date("2026-01-01T07:00")` lại hiểu là
 * giờ **máy** (UTC+7) → lệch 7 giờ. Hàm này bù lại: chuỗi không có `Z`/offset thì coi là UTC.
 */
export function parseServerDateTime(value: string | null | undefined): Date | null {
  if (!value) return null
  const hasZone = /(?:Z|[+-]\d{2}:?\d{2})$/.test(value)
  const date = new Date(hasZone ? value : `${value}Z`)
  return Number.isNaN(date.getTime()) ? null : date
}

export function formatDate(value: string | null | undefined): string {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '—'
  return date.toLocaleDateString('vi-VN')
}

export function formatDateTime(value: string | null | undefined): string {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '—'
  return date.toLocaleString('vi-VN')
}

/** Cửa sổ được coi là "đang online" sau lần hoạt động gần nhất. */
const ONLINE_WINDOW_MS = 2 * 60 * 1000

/** User có online tại thời điểm `now` không (đã hoạt động trong ONLINE_WINDOW)? */
export function isOnline(lastActiveAt: string | null | undefined, now: Date = new Date()): boolean {
  if (!lastActiveAt) return false
  const time = new Date(lastActiveAt).getTime()
  if (Number.isNaN(time)) return false
  return now.getTime() - time <= ONLINE_WINDOW_MS
}

/**
 * Thời gian tương đối tiếng Việt, tự làm mới bằng `now`: "vừa xong",
 * "5 phút trước", "3 giờ trước", "2 ngày trước", rồi fallback ngày tháng.
 */
export function formatRelativeTime(
  value: string | null | undefined,
  now: Date = new Date(),
): string | null {
  if (!value) return null
  const time = new Date(value).getTime()
  if (Number.isNaN(time)) return null
  const diffMs = Math.max(now.getTime() - time, 0)
  const minutes = Math.floor(diffMs / 60_000)
  if (minutes < 1) return 'vừa xong'
  if (minutes < 60) return `${minutes} phút trước`
  const hours = Math.floor(minutes / 60)
  if (hours < 24) return `${hours} giờ trước`
  const days = Math.floor(hours / 24)
  if (days < 7) return `${days} ngày trước`
  return new Date(value).toLocaleDateString('vi-VN')
}

/** Nhãn tiếng Việt cho enum trạng thái. */
export function enumLabel(value: string | null | undefined): string {
  if (!value) return '—'
  return value
    .toLowerCase()
    .split('_')
    .map((part) => part.charAt(0).toUpperCase() + part.slice(1))
    .join(' ')
}

function readTriple(n: number, showZeroHundred: boolean): string {
  const digits = ['không', 'một', 'hai', 'ba', 'bốn', 'năm', 'sáu', 'bảy', 'tám', 'chín']
  const h = Math.floor(n / 100)
  const t = Math.floor((n % 100) / 10)
  const u = n % 10
  const res: string[] = []
  if (h > 0 || showZeroHundred) {
    res.push(digits[h] + ' trăm')
  }
  if (t > 1) {
    res.push(digits[t] + ' mươi')
    if (u === 1) res.push('mốt')
    else if (u === 5) res.push('lăm')
    else if (u > 0) res.push(digits[u])
  } else if (t === 1) {
    res.push('mười')
    if (u === 5) res.push('lăm')
    else if (u > 0) res.push(digits[u])
  } else if (u > 0) {
    if (h > 0 || showZeroHundred) res.push('lẻ ' + digits[u])
    else res.push(digits[u])
  }
  return res.join(' ')
}

/** Chuyển số tiền VND thành chữ tiếng Việt (ví dụ: 250000 -> "Hai trăm năm mươi nghìn đồng"). */
export function numberToVietnameseWords(num: number | null | undefined): string {
  if (num == null || Number.isNaN(num) || num === 0) return 'Không đồng'
  const scales = ['', 'nghìn', 'triệu', 'tỷ']
  let n = Math.abs(Math.floor(num))
  const groups: number[] = []
  while (n > 0) {
    groups.push(n % 1000)
    n = Math.floor(n / 1000)
  }
  const words: string[] = []
  for (let i = groups.length - 1; i >= 0; i--) {
    const grp = groups[i]
    if (grp > 0) {
      const showZeroHundred = i < groups.length - 1
      const grpText = readTriple(grp, showZeroHundred)
      words.push(grpText)
      if (scales[i]) words.push(scales[i])
    }
  }
  const result = words.join(' ').replace(/\s+/g, ' ').trim()
  if (!result) return 'Không đồng'
  return result.charAt(0).toUpperCase() + result.slice(1) + ' đồng'
}

/** Viết gọn đơn vị tiền tệ: ví dụ 250000 -> "250K", 1500000 -> "1.5Tr" */
export function formatCompactVnd(num: number | null | undefined): string {
  if (num == null || Number.isNaN(num) || num === 0) return '0 đ'
  const abs = Math.abs(num)
  if (abs >= 1_000_000_000) {
    return `${(num / 1_000_000_000).toFixed(abs % 1_000_000_000 === 0 ? 0 : 1)} Tỷ`
  }
  if (abs >= 1_000_000) {
    return `${(num / 1_000_000).toFixed(abs % 1_000_000 === 0 ? 0 : 1)} Triệu`
  }
  if (abs >= 1_000) {
    return `${(num / 1_000).toFixed(abs % 1_000 === 0 ? 0 : 1)} Nghìn`
  }
  return `${num} đ`
}
