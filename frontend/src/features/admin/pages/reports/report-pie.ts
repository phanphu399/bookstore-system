/** Suất biểu diễn trong biểu đồ tròn: một nhóm (chiều) và giá trị chỉ số tương ứng. */
export interface PieSliceData {
  name: string
  value: number
}

export interface BuildPieSlicesInput {
  rows: readonly Record<string, unknown>[]
  dimension: string
  metric: string
  /** Tổng toàn kỳ lấy từ `totals`, không phải tổng các dòng đang hiển thị. */
  total: number
  /** Backend chỉ trả top N; true khi còn nhóm bị cắt. */
  truncated: boolean
}

const UNKNOWN_LABEL = '(Chưa xác định)'
export const PIE_OTHER_LABEL = 'Khác'

function toFiniteNumber(value: unknown): number {
  const parsed = typeof value === 'number' ? value : Number(value)
  return Number.isFinite(parsed) ? parsed : 0
}

/** Nhãn cho một nhóm, đồng nhất với cách bảng phân nhóm hiển thị giá trị thiếu. */
export function pieSliceLabel(value: unknown): string {
  return value === null || value === undefined || String(value).trim() === ''
    ? UNKNOWN_LABEL
    : String(value)
}

/**
 * Chuyển các dòng top-N thành suất tròn. Nhóm bị cắt được gộp thành "Khác" bằng
 * hiệu số giữa tổng toàn kỳ và tổng các suất đang có — chỉ khi tổng cộng dồn được
 * phép trừ này, nếu không tỷ trọng sẽ sai.
 */
export function buildPieSlices(input: BuildPieSlicesInput): PieSliceData[] {
  const slices: PieSliceData[] = []
  let shown = 0

  for (const row of input.rows) {
    const value = toFiniteNumber(row[input.metric])
    if (value <= 0) {
      continue
    }
    slices.push({ name: pieSliceLabel(row[input.dimension]), value })
    shown += value
  }

  if (input.truncated && input.total > shown) {
    slices.push({ name: PIE_OTHER_LABEL, value: input.total - shown })
  }

  return slices
}

/** Tỷ trọng theo tổng toàn kỳ; trả null khi không có cơ sở để chia tỷ lệ. */
export function pieSharePercent(value: number, total: number): number | null {
  if (!Number.isFinite(value) || !Number.isFinite(total) || total <= 0) {
    return null
  }
  return Math.round((value / total) * 1000) / 10
}
