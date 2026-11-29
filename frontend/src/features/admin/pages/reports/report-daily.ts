import { addDays, isValidIsoDate } from './report-dates.ts'

export interface DailyRevenuePoint {
  bucket: string
  value: number
}

/**
 * Chuỗi doanh thu theo ngày, lấp các ngày không có dữ liệu bằng 0.
 *
 * Backend chỉ trả các bucket có dòng dữ liệu và giới hạn 400 điểm gần nhất, nên
 * phải tự điền các ngày trống nếu không cột ngày sẽ bị gapped và đọc nhầm xu hướng.
 */
export function buildDailyRevenuePoints(
  series: readonly Record<string, unknown>[],
  metric: string,
): DailyRevenuePoint[] {
  const byDate = new Map<string, number>()
  for (const row of series) {
    const bucket = String(row.bucket ?? '')
    if (!isValidIsoDate(bucket)) {
      continue
    }
    const raw = row[metric]
    const value = typeof raw === 'number' ? raw : Number(raw)
    byDate.set(bucket, Number.isFinite(value) ? value : 0)
  }
  if (byDate.size === 0) {
    return []
  }

  const dates = [...byDate.keys()].sort()
  const last = dates[dates.length - 1]
  if (!last) {
    return []
  }

  const points: DailyRevenuePoint[] = []
  let cursor = dates[0]
  // Giới hạn phòng thủ: seed dữ liệu sai không thể làm treo trình duyệt.
  while (cursor && cursor <= last && points.length < 500) {
    points.push({ bucket: cursor, value: byDate.get(cursor) ?? 0 })
    const next = addDays(cursor, 1)
    if (next === cursor) {
      break
    }
    cursor = next
  }
  return points
}

/** Ngày có doanh thu cao nhất — dùng làm tóm tắt text cho người dùng không nhìn màu. */
export function peakDailyRevenue(points: readonly DailyRevenuePoint[]): DailyRevenuePoint | null {
  return points.reduce<DailyRevenuePoint | null>(
    (best, point) => (!best || point.value > best.value ? point : best),
    null,
  )
}
