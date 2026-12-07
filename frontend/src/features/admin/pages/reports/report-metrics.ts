import type {
  ReportComparison,
  ReportDatasetCatalog,
  ReportMetricFormat,
  ReportQueryRequest,
} from '@/types/report.ts'
import { formatReportValue } from './report-format.ts'

export type MetricPolarity = 'positive_good' | 'negative_good' | 'neutral'
export type ComparisonTone = 'favorable' | 'unfavorable' | 'neutral'

export interface MetricMeta {
  polarity: MetricPolarity
  description?: string
  additive?: boolean
}

/**
 * Ngữ nghĩa nghiệp vụ chuẩn xác cho từng chỉ số (khớp SQL ở backend).
 * Tránh suy diễn sai như coi `netRevenue` là lợi nhuận hay `orders` chỉ là đơn thành công.
 */
const METRIC_META: Record<string, MetricMeta> = {
  netRevenue: {
    polarity: 'positive_good',
    additive: true,
    description:
      'Tổng thanh toán của các đơn ở trạng thái Đã xác nhận, Đang giao hoặc Đã giao (CONFIRMED / SHIPPING / DELIVERED). Không phải lợi nhuận hay doanh thu sau hoàn tiền.',
  },
  revenue: {
    polarity: 'positive_good',
    additive: true,
    description:
      'Tổng thanh toán của mọi đơn hàng trong phạm vi lọc (bao gồm cả đơn chờ xác nhận và đơn đã huỷ).',
  },
  subtotal: {
    polarity: 'positive_good',
    additive: true,
    description: 'Tổng tiền hàng trước phí vận chuyển và trước chiết khấu voucher.',
  },
  orders: {
    polarity: 'positive_good',
    additive: true,
    description: 'Tổng số đơn hàng phát sinh trong phạm vi lọc (mọi trạng thái).',
  },
  cancelledOrders: {
    polarity: 'negative_good',
    additive: true,
    description: 'Số đơn có trạng thái Đã huỷ (CANCELLED) trong phạm vi lọc.',
  },
  cancelledAmount: {
    polarity: 'negative_good',
    additive: true,
    description: 'Tổng giá trị thanh toán của các đơn đã bị huỷ.',
  },
  customers: {
    polarity: 'positive_good',
    additive: false,
    description: 'Số khách hàng duy nhất (distinct) có phát sinh giao dịch trong kỳ.',
  },
  newCustomers: {
    polarity: 'positive_good',
    additive: false,
    description: 'Số khách hàng có đơn đầu tiên nằm trong khoảng thời gian đã chọn.',
  },
  units: {
    polarity: 'positive_good',
    additive: true,
    description: 'Tổng số lượng cuốn sách.',
  },
  aov: {
    polarity: 'positive_good',
    additive: false,
    description: 'Giá trị đơn hàng trung bình = Tổng thanh toán / Số đơn.',
  },
  discount: {
    polarity: 'neutral',
    additive: true,
    description: 'Tổng tiền chiết khấu từ voucher trên các đơn trong kỳ.',
  },
  discountRate: {
    polarity: 'neutral',
    additive: false,
    description: 'Tỉ lệ chiết khấu = Tổng chiết khấu / Tổng tiền hàng (%).',
  },
  shippingFee: {
    polarity: 'neutral',
    additive: true,
    description: 'Tổng phí vận chuyển trước giảm giá.',
  },
  shippingNet: {
    polarity: 'neutral',
    additive: true,
    description: 'Phí vận chuyển thực thu sau khi trừ giảm phí vận chuyển.',
  },
  books: {
    polarity: 'neutral',
    additive: true,
    description: 'Số đầu sách đang hiển thị trong catalog khớp bộ lọc (theo ngày cập nhật sách).',
  },
  stock: {
    polarity: 'neutral',
    additive: true,
    description: 'Tổng số lượng tồn kho hiện tại của các sách khớp bộ lọc (không phải tồn kho lịch sử).',
  },
  stockValue: {
    polarity: 'neutral',
    additive: true,
    description: 'Giá trị tồn kho hiện tại = Tổng (tồn kho × giá bán hiện hành).',
  },
  outOfStock: {
    polarity: 'negative_good',
    additive: true,
    description: 'Số cuốn sách hiện có tồn kho bằng 0.',
  },
  lowStock: {
    polarity: 'negative_good',
    additive: true,
    description: 'Số cuốn sách hiện còn từ 1 đến 10 cuốn.',
  },
  soldUnits: {
    polarity: 'positive_good',
    additive: true,
    description: 'Tổng số lượng đã bán tích luỹ của các cuốn sách khớp bộ lọc.',
  },
  soldRevenue: {
    polarity: 'positive_good',
    additive: true,
    description: 'Doanh thu tích luỹ từ các đơn đã xác nhận của các cuốn sách khớp bộ lọc.',
  },
  sellThroughRate: {
    polarity: 'positive_good',
    additive: false,
    description: 'Tỉ lệ đã bán trên tồn kho hiện tại (%).',
  },
  reviews: {
    polarity: 'positive_good',
    additive: true,
    description: 'Số lượt đánh giá trong phạm vi lọc.',
  },
  avgRating: {
    polarity: 'positive_good',
    additive: false,
    description: 'Điểm đánh giá trung bình có trọng số.',
  },
  uses: {
    polarity: 'positive_good',
    additive: true,
    description: 'Tổng số lượt áp dụng mã voucher.',
  },
  discountAmount: {
    polarity: 'neutral',
    additive: true,
    description: 'Tổng số tiền đã giảm từ voucher.',
  },
  zeroResultSearches: {
    polarity: 'negative_good',
    additive: true,
    description: 'Số lượt tìm kiếm không trả về kết quả nào.',
  },
  zeroResultRate: {
    polarity: 'negative_good',
    additive: false,
    description: 'Tỉ lệ lượt tìm kiếm không ra kết quả (%).',
  },
}

export function getMetricMeta(key: string): MetricMeta {
  return METRIC_META[key] ?? { polarity: 'neutral', additive: false }
}

export function isAdditiveMetric(key: string, format?: ReportMetricFormat | null): boolean {
  const meta = METRIC_META[key]
  if (meta?.additive !== undefined) {
    return meta.additive
  }
  return format === 'currency' || format === 'count'
}

export interface ComparisonDisplay {
  status: 'unchanged' | 'new_activity' | 'compared'
  direction: 'up' | 'down' | 'flat'
  tone: ComparisonTone
  primaryText: string
  secondaryText: string
  absoluteDiff: number
}

function formatSignedDiff(diff: number, format?: ReportMetricFormat | null): string {
  const sign = diff > 0 ? '+' : diff < 0 ? '−' : ''
  const abs = Math.abs(diff)
  if (format === 'percent') {
    return `${sign}${abs.toLocaleString('vi-VN', { maximumFractionDigits: 2 })} điểm %`
  }
  return `${sign}${formatReportValue(abs, format)}`
}

function resolveTone(polarity: MetricPolarity, direction: 'up' | 'down' | 'flat'): ComparisonTone {
  if (direction === 'flat' || polarity === 'neutral') {
    return 'neutral'
  }
  if (polarity === 'positive_good') {
    return direction === 'up' ? 'favorable' : 'unfavorable'
  }
  return direction === 'down' ? 'favorable' : 'unfavorable'
}

/**
 * Tính toán hiển thị so sánh kỳ trước:
 * - Xử lý đúng `current === 0 && previous === 0` (không đổi).
 * - Xử lý `previous === 0 && current !== 0` (không sinh Infinity/NaN hoặc +100%).
 * - Phân biệt "điểm phần trăm" cho chỉ số dạng `percent`.
 * - Đánh màu theo chiều tốt/xấu của từng chỉ số.
 */
export function computeComparisonDisplay(item: ReportComparison): ComparisonDisplay {
  const current = Number(item.current) || 0
  const previous = Number(item.previous) || 0
  const absoluteDiff = current - previous
  const polarity = getMetricMeta(item.key).polarity

  if (current === 0 && previous === 0) {
    return {
      status: 'unchanged',
      direction: 'flat',
      tone: 'neutral',
      primaryText: 'Không thay đổi',
      secondaryText: `Kỳ trước ${formatReportValue(0, item.format)}`,
      absoluteDiff: 0,
    }
  }

  const direction: 'up' | 'down' | 'flat' =
    absoluteDiff > 0 ? 'up' : absoluteDiff < 0 ? 'down' : 'flat'
  const tone = resolveTone(polarity, direction)
  const signedDiff = formatSignedDiff(absoluteDiff, item.format)

  if (previous === 0) {
    return {
      status: 'new_activity',
      direction,
      tone,
      primaryText: signedDiff,
      secondaryText: `Kỳ trước bằng 0 (không tính % thay đổi)`,
      absoluteDiff,
    }
  }

  const computedPct =
    item.changePercent !== null && item.changePercent !== undefined
      ? item.changePercent
      : ((current - previous) / Math.abs(previous)) * 100
  const roundedPct = Math.round(computedPct * 10) / 10
  const pctSign = roundedPct > 0 ? '+' : roundedPct < 0 ? '−' : ''
  const pctText = `${pctSign}${Math.abs(roundedPct).toLocaleString('vi-VN', { maximumFractionDigits: 1 })}%`

  if (item.format === 'percent') {
    return {
      status: 'compared',
      direction,
      tone,
      primaryText: signedDiff,
      secondaryText: `tương đối ${pctText} · kỳ trước ${formatReportValue(previous, item.format)}`,
      absoluteDiff,
    }
  }

  return {
    status: 'compared',
    direction,
    tone,
    primaryText: pctText,
    secondaryText: `${signedDiff} · kỳ trước ${formatReportValue(previous, item.format)}`,
    absoluteDiff,
  }
}

const PRIORITY_METRICS_BY_DATASET: Record<string, string[]> = {
  sales: ['netRevenue', 'orders', 'customers', 'cancelledOrders', 'aov', 'revenue'],
  products: ['revenue', 'units', 'orders', 'customers', 'aov'],
  inventory: ['books', 'stock', 'stockValue', 'outOfStock', 'lowStock', 'soldUnits'],
  customers: ['customers', 'orders', 'paidValue', 'lifetimeValue'],
  reviews: ['reviews', 'avgRating', 'fiveStars', 'oneStar'],
  vouchers: ['uses', 'discountAmount', 'revenue', 'orders'],
  search: ['searches', 'uniqueQueries', 'zeroResultSearches', 'zeroResultRate'],
}

/** Chọn tối đa 4 chỉ số ưu tiên cho hàng KPI nổi bật. */
export function selectPriorityMetricKeys(datasetKey: string, selectedMetrics: string[]): string[] {
  const priorityList = PRIORITY_METRICS_BY_DATASET[datasetKey] ?? []
  const prioritized = priorityList.filter((key) => selectedMetrics.includes(key))
  const remaining = selectedMetrics.filter((key) => !prioritized.includes(key))
  return [...prioritized, ...remaining].slice(0, 4)
}

const QUICK_BREAKDOWN_BY_DATASET: Record<string, string[]> = {
  sales: ['status', 'paymentMethod', 'province', 'voucherCode'],
  products: ['category', 'author', 'publisher', 'province'],
  inventory: ['category', 'author', 'publisher', 'stockState'],
  customers: ['province', 'status', 'hasPhone'],
  reviews: ['ratingBucket', 'status', 'category', 'author'],
  vouchers: ['code', 'type', 'orderStatus', 'paymentMethod'],
  search: ['query', 'searchMode', 'category', 'audience'],
}

export function getQuickBreakdownDimensions(dataset: ReportDatasetCatalog): string[] {
  const preferred = QUICK_BREAKDOWN_BY_DATASET[dataset.key] ?? []
  const available = new Set(dataset.dimensions.map((d) => d.key))
  const matched = preferred.filter((key) => available.has(key))
  if (matched.length > 0) {
    return matched
  }
  return dataset.dimensions
    .filter((d) => d.type === 'STRING')
    .slice(0, 4)
    .map((d) => d.key)
}

/** Làm sạch cấu hình khi chuyển dataset hoặc áp dụng preset để không gửi key không hợp lệ. */
export function sanitizeRequestForDataset(
  req: ReportQueryRequest,
  dataset: ReportDatasetCatalog,
): ReportQueryRequest {
  const validDimensions = new Set(dataset.dimensions.map((d) => d.key))
  const validMetrics = new Set(dataset.metrics.map((m) => m.key))
  const validFilters = new Set([
    ...dataset.filters.map((f) => f.key),
    ...dataset.dimensions.map((d) => d.key),
  ])

  const dimensions = (req.dimensions ?? []).filter((key) => validDimensions.has(key))
  const metrics = (req.metrics ?? []).filter((key) => validMetrics.has(key))
  const finalMetrics = metrics.length > 0 ? metrics : dataset.defaultMetrics

  const filterGroups = (req.filterGroups ?? [])
    .map((group) => ({
      operator: group.operator,
      filters: group.filters.filter((f) => validFilters.has(f.field)),
    }))
    .filter((group) => group.filters.length > 0)

  const sortMetric =
    req.sortMetric && validMetrics.has(req.sortMetric) ? req.sortMetric : undefined

  return {
    ...req,
    dataset: dataset.key,
    dimensions,
    metrics: finalMetrics,
    filterGroups,
    sortMetric,
  }
}

/** So sánh sâu hai cấu hình request để nhận diện thay đổi chưa áp dụng. */
export function isRequestEqual(a: ReportQueryRequest | null, b: ReportQueryRequest | null): boolean {
  if (a === b) return true
  if (!a || !b) return false
  return (
    a.dataset === b.dataset &&
    a.from === b.from &&
    a.to === b.to &&
    a.granularity === b.granularity &&
    Boolean(a.compare) === Boolean(b.compare) &&
    (a.sortMetric ?? null) === (b.sortMetric ?? null) &&
    Boolean(a.sortDesc ?? true) === Boolean(b.sortDesc ?? true) &&
    (a.limit ?? 2000) === (b.limit ?? 2000) &&
    JSON.stringify(a.dimensions) === JSON.stringify(b.dimensions) &&
    JSON.stringify(a.metrics) === JSON.stringify(b.metrics) &&
    JSON.stringify(a.filterGroups) === JSON.stringify(b.filterGroups)
  )
}
