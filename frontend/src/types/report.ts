/**
 * Kiểu dữ liệu cho báo cáo tùy biến, khớp với DTO của backend
 * (`com.bookstore.report.dto`).
 *
 * Nhãn tiếng Việt cho toán tử/độ mịn/định dạng nằm luôn ở đây để UI không phải tự
 * dịch tên khoá do server gửi.
 */

export type ReportFieldType = 'STRING' | 'NUMBER' | 'DATE' | 'BOOLEAN'

export type ReportGranularity = 'NONE' | 'DAY' | 'WEEK' | 'MONTH' | 'QUARTER' | 'YEAR'

export type ReportOperator =
  | 'EQ'
  | 'NE'
  | 'GT'
  | 'GTE'
  | 'LT'
  | 'LTE'
  | 'IN'
  | 'NOT_IN'
  | 'CONTAINS'
  | 'STARTS_WITH'
  | 'BETWEEN'
  | 'IS_NULL'
  | 'NOT_NULL'

export type ReportMetricFormat = 'count' | 'currency' | 'percent' | 'decimal' | 'rating'

/** Một chiều gom nhóm hoặc một chỉ số đo được mà server cho phép chọn. */
export interface ReportOption {
  key: string
  label: string
  format?: ReportMetricFormat | null
  type: ReportFieldType
}

export interface ReportDatasetCatalog {
  key: string
  label: string
  description?: string | null
  grainNote?: string | null
  dimensions: ReportOption[]
  metrics: ReportOption[]
  filters: ReportOption[]
  defaultDimensions: string[]
  defaultMetrics: string[]
}

export interface ReportCatalogResponse {
  datasets: ReportDatasetCatalog[]
}

export interface ReportFilter {
  field: string
  operator: ReportOperator
  values: string[]
}

/** Nhóm điều kiện nối bằng AND/OR; các nhóm luôn nối với nhau bằng AND. */
export interface ReportFilterGroup {
  operator: 'AND' | 'OR'
  filters: ReportFilter[]
}

export interface ReportQueryRequest {
  dataset: string
  from: string
  to: string
  granularity: ReportGranularity
  dimensions: string[]
  metrics: string[]
  filterGroups: ReportFilterGroup[]
  sortMetric?: string | null
  sortDesc?: boolean
  compare?: boolean
  limit?: number
}

export interface ReportColumn {
  key: string
  label: string
  role: 'dimension' | 'metric'
  format?: ReportMetricFormat | null
  type: ReportFieldType
}

export interface ReportComparison {
  key: string
  label: string
  format?: ReportMetricFormat | null
  current: number
  previous: number
  changePercent: number | null
}

export interface ReportAppliedFilter {
  field: string
  label: string
  operator: ReportOperator
  values: string[]
  describe: string
}

export interface ReportResponse {
  dataset: string
  datasetLabel: string
  granularity: ReportGranularity
  from: string
  to: string
  columns: ReportColumn[]
  rows: Record<string, unknown>[]
  totals: Record<string, unknown>
  series: Record<string, unknown>[]
  comparison: ReportComparison[]
  appliedFilters: ReportAppliedFilter[]
  generatedAt: string
  truncated: boolean
}

export const GRANULARITY_LABELS: Record<ReportGranularity, string> = {
  NONE: 'Không nhóm theo thời gian',
  DAY: 'Theo ngày',
  WEEK: 'Theo tuần',
  MONTH: 'Theo tháng',
  QUARTER: 'Theo quý',
  YEAR: 'Theo năm',
}

/**
 * Nhóm toán tử theo số giá trị cần nhập, để UI dựng đúng ô nhập.
 * `values: 0` nghĩa là không cần giá trị (IS_NULL/NOT_NULL).
 */
export interface ReportOperatorSpec {
  value: ReportOperator
  label: string
  values: 0 | 1 | 2 | 'many'
}

export const REPORT_OPERATORS: ReportOperatorSpec[] = [
  { value: 'EQ', label: 'bằng', values: 1 },
  { value: 'NE', label: 'khác', values: 1 },
  { value: 'GT', label: 'lớn hơn', values: 1 },
  { value: 'GTE', label: 'lớn hơn hoặc bằng', values: 1 },
  { value: 'LT', label: 'nhỏ hơn', values: 1 },
  { value: 'LTE', label: 'nhỏ hơn hoặc bằng', values: 1 },
  { value: 'BETWEEN', label: 'trong khoảng', values: 2 },
  { value: 'IN', label: 'thuộc danh sách', values: 'many' },
  { value: 'NOT_IN', label: 'không thuộc danh sách', values: 'many' },
  { value: 'CONTAINS', label: 'chứa', values: 1 },
  { value: 'STARTS_WITH', label: 'bắt đầu bằng', values: 1 },
  { value: 'IS_NULL', label: 'trống', values: 0 },
  { value: 'NOT_NULL', label: 'có giá trị', values: 0 },
]

export const OPERATOR_LABELS: Record<ReportOperator, string> = REPORT_OPERATORS.reduce(
  (labels, operator) => {
    labels[operator.value] = operator.label
    return labels
  },
  {} as Record<ReportOperator, string>,
)

/** Trường dạng chữ mới được dùng CONTAINS/STARTS_WITH; số và ngày thì so sánh quanh hơn. */
export function operatorSpec(operator: ReportOperator): ReportOperatorSpec {
  return REPORT_OPERATORS.find((spec) => spec.value === operator) ?? REPORT_OPERATORS[0]
}

export function allowedOperators(type: ReportFieldType): ReportOperatorSpec[] {
  const comparison: ReportOperatorSpec[] = [
    operatorSpec('EQ'),
    operatorSpec('NE'),
    operatorSpec('GT'),
    operatorSpec('GTE'),
    operatorSpec('LT'),
    operatorSpec('LTE'),
    operatorSpec('BETWEEN'),
    operatorSpec('IN'),
    operatorSpec('NOT_IN'),
    operatorSpec('IS_NULL'),
    operatorSpec('NOT_NULL'),
  ]
  if (type === 'STRING') {
    return [...comparison, operatorSpec('CONTAINS'), operatorSpec('STARTS_WITH')]
  }
  if (type === 'BOOLEAN') {
    return [operatorSpec('EQ'), operatorSpec('NE')]
  }
  return comparison
}

/** Khoảng ngày xem trước, tính theo giờ máy (server dùng Asia/Ho_Chi_Minh). */
export function daysAgo(days: number): string {
  const date = new Date()
  date.setDate(date.getDate() - days)
  return toDateInput(date)
}

export function toDateInput(date: Date): string {
  const year = date.getFullYear()
  const month = `${date.getMonth() + 1}`.padStart(2, '0')
  const day = `${date.getDate()}`.padStart(2, '0')
  return `${year}-${month}-${day}`
}

export const DATE_PRESETS: { label: string; from: () => string; to: () => string }[] = [
  { label: 'Hôm nay', from: () => daysAgo(0), to: () => daysAgo(0) },
  { label: '7 ngày', from: () => daysAgo(6), to: () => daysAgo(0) },
  { label: '30 ngày', from: () => daysAgo(29), to: () => daysAgo(0) },
  { label: '90 ngày', from: () => daysAgo(89), to: () => daysAgo(0) },
  { label: '12 tháng', from: () => daysAgo(364), to: () => daysAgo(0) },
]