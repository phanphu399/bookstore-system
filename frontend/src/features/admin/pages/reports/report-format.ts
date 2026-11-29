import type { ReportColumn, ReportMetricFormat } from '@/types/report.ts'
import { formatCurrency, formatNumber } from '../../../../lib/format.ts'

/** `currency` trong backend là VND nên dùng định dạng tiền Việt Nam, không phải USD. */
export function formatReportValue(value: unknown, format?: ReportMetricFormat | null): string {
  if (value == null || value === '') {
    return '—'
  }
  const numeric = typeof value === 'number' ? value : Number(value)
  switch (format) {
    case 'currency':
      return Number.isFinite(numeric) ? formatCurrency(numeric) : String(value)
    case 'percent':
      return Number.isFinite(numeric) ? `${numeric.toLocaleString('vi-VN')}%` : String(value)
    case 'decimal':
      return Number.isFinite(numeric)
        ? numeric.toLocaleString('vi-VN', { maximumFractionDigits: 2 })
        : String(value)
    case 'rating':
      return Number.isFinite(numeric)
        ? `${numeric.toLocaleString('vi-VN', { maximumFractionDigits: 1 })} ★`
        : String(value)
    case 'count':
      return Number.isFinite(numeric) ? formatNumber(numeric) : String(value)
    default:
      return String(value)
  }
}

/** Rút gọn số trên trục biểu đồ: 1,2k / 3,4tr / 1,2 tỷ, không nhét cả "₫" vào tick. */
export function formatCompactReportValue(value: number, format?: ReportMetricFormat | null): string {
  if (format === 'percent') {
    return `${value.toLocaleString('vi-VN')}%`
  }
  if (!Number.isFinite(value)) {
    return '—'
  }
  const absolute = Math.abs(value)
  if (absolute >= 1_000_000_000) {
    return `${(value / 1_000_000_000).toLocaleString('vi-VN', { maximumFractionDigits: 1 })} tỷ`
  }
  if (absolute >= 1_000_000) {
    return `${(value / 1_000_000).toLocaleString('vi-VN', { maximumFractionDigits: 1 })} tr`
  }
  if (absolute >= 1_000) {
    return `${(value / 1_000).toLocaleString('vi-VN', { maximumFractionDigits: 1 })}k`
  }
  return value.toLocaleString('vi-VN')
}

/** Định dạng giá trị theo cột, dùng cho cả bảng lẫn tooltip biểu đồ. */
export function formatCell(row: Record<string, unknown>, column: ReportColumn): string {
  return formatReportValue(row[column.key], column.format)
}