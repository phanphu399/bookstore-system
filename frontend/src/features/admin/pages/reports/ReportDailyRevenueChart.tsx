import { useMemo, useState } from 'react'
import { ChartColumn } from 'lucide-react'
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  ReferenceDot,
  ReferenceLine,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import type { ReportDatasetCatalog, ReportOption, ReportQueryRequest } from '@/types/report.ts'
import { Select } from '@/features/shared/ui/Select.tsx'
import { Skeleton } from '@/features/shared/ui/Skeleton.tsx'
import { CROSSHAIR_LINE_PROPS, resolveActiveIndex } from './report-crosshair.ts'
import { CrosshairMarker } from './ReportCrosshairMarker.tsx'
import { formatDateVi, formatBucketLabel } from './report-dates.ts'
import { buildDailyRevenuePoints, peakDailyRevenue } from './report-daily.ts'
import { formatCompactReportValue, formatReportValue } from './report-format.ts'
import { useReportQuery } from './useReportQuery.ts'

export interface ReportDailyRevenueChartProps {
  dataset: ReportDatasetCatalog
  applied: ReportQueryRequest
}

/** Chọn chỉ số tiền phù hợp nhất; dataset không có chỉ số tiền thì ẩn widget. */
function pickRevenueMetric(metrics: readonly ReportOption[]): ReportOption | null {
  return (
    metrics.find((m) => m.key === 'netRevenue' && m.format === 'currency') ??
    metrics.find((m) => m.format === 'currency') ??
    metrics.find((m) => /revenue|doanh.?thu/i.test(m.key)) ??
    null
  )
}

interface DailyTooltipItem {
  payload?: { bucket?: string; value?: number }
}

/** Recharts đẩy payload dạng unknown; thu hẹp tại chỗ thay vì ép kiểu. */
function toTooltipItem(value: unknown): DailyTooltipItem | null {
  if (!Array.isArray(value) || typeof value[0] !== 'object' || value[0] === null) {
    return null
  }
  const first = value[0] as Record<string, unknown>
  const payload = first.payload
  if (typeof payload !== 'object' || payload === null) {
    return null
  }
  return { payload: payload as DailyTooltipItem['payload'] }
}

/**
 * Doanh thu theo từng ngày trong cùng khoảng thời gian/bộ lọc đang áp dụng.
 * Truy vấn độc lập `granularity: DAY` để biểu đồ này luôn có ý nghĩa dù admin đang
 * xem báo cáo theo tháng/quý hoặc không nhóm thời gian.
 */
export function ReportDailyRevenueChart({ dataset, applied }: ReportDailyRevenueChartProps) {
  const revenueMetric = useMemo(
    () => pickRevenueMetric(dataset.metrics),
    [dataset.metrics],
  )
  const currencyMetrics = useMemo(
    () => dataset.metrics.filter((m) => m.format === 'currency'),
    [dataset.metrics],
  )

  const [metricKey, setMetricKey] = useState(revenueMetric?.key ?? '')
  const activeMetric = currencyMetrics.find((m) => m.key === metricKey) ?? revenueMetric
  const metricFormat = activeMetric?.format

  const request = useMemo<ReportQueryRequest>(
    () => ({
      dataset: applied.dataset,
      from: applied.from,
      to: applied.to,
      granularity: 'DAY',
      dimensions: [],
      metrics: activeMetric ? [activeMetric.key] : [],
      filterGroups: applied.filterGroups,
      compare: false,
    }),
    [applied.dataset, applied.from, applied.to, applied.filterGroups, activeMetric],
  )

  const daily = useReportQuery(request, Boolean(activeMetric))
  const points = useMemo(
    () => buildDailyRevenuePoints(daily.data?.series ?? [], activeMetric?.key ?? ''),
    [daily.data?.series, activeMetric?.key],
  )
  const [hoveredIndex, setHoveredIndex] = useState<number | null>(null)
  const peak = useMemo(() => peakDailyRevenue(points), [points])
  const peakIndex = peak ? points.indexOf(peak) : -1
  const hoveredPoint = hoveredIndex !== null ? points[hoveredIndex] : undefined
  const hoveredColor = hoveredIndex === peakIndex ? 'var(--chart-3)' : 'var(--chart-1)'

  if (!revenueMetric) {
    return null
  }

  const total = toFiniteNumber(daily.data?.totals?.[activeMetric?.key ?? ''])
  const summary =
    `${activeMetric?.label ?? 'Doanh thu'} trong kỳ: ${formatReportValue(total, metricFormat)}` +
    (peak && peak.value > 0
      ? `, cao nhất ngày ${formatDateVi(peak.bucket)} (${formatReportValue(peak.value, metricFormat)})`
      : '')

  return (
    <section
      aria-label="Biểu đồ doanh thu theo ngày"
      className="rounded-xl border border-border bg-card p-4 space-y-3"
    >
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <ChartColumn className="h-4 w-4 text-muted-foreground" aria-hidden="true" />
          <h3 className="text-sm font-semibold text-foreground">
            Doanh thu theo ngày
          </h3>
        </div>
        {currencyMetrics.length > 1 && (
          <Select
            wrapperClassName="w-56"
            aria-label="Chỉ số doanh thu theo ngày"
            value={activeMetric?.key ?? ''}
            onChange={(event) => setMetricKey(event.target.value)}
          >
            {currencyMetrics.map((metric) => (
              <option key={metric.key} value={metric.key}>
                {metric.label}
              </option>
            ))}
          </Select>
        )}
      </div>

      {daily.isLoading ? (
        <Skeleton className="h-[260px] w-full rounded-lg" />
      ) : daily.isError ? (
        <div className="rounded-lg border border-destructive/30 bg-destructive/5 p-3 text-xs text-destructive">
          Không tải được doanh thu theo ngày.{' '}
          <button type="button" className="font-medium underline" onClick={() => daily.refetch()}>
            Thử lại
          </button>
        </div>
      ) : points.length === 0 ? (
        <p className="py-6 text-center text-sm text-muted-foreground">
          Không có dữ liệu doanh thu theo ngày trong phạm vi đang chọn.
        </p>
      ) : (
        <>
          <div role="img" aria-label={summary} className="h-[260px] w-full">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart
                data={points}
                margin={{ top: 8, right: 12, bottom: 0, left: 4 }}
                onMouseMove={(state) => setHoveredIndex(resolveActiveIndex(state, points.length))}
                onMouseLeave={() => setHoveredIndex(null)}
              >
                <CartesianGrid strokeDasharray="3 3" className="stroke-border" vertical={false} />
                <XAxis
                  dataKey="bucket"
                  tick={{ fontSize: 11, fill: 'currentColor' }}
                  className="text-muted-foreground"
                  minTickGap={24}
                  tickFormatter={(bucket: string) => formatBucketLabel(bucket, 'DAY')}
                />
                <YAxis
                  width={58}
                  tick={{ fontSize: 11, fill: 'currentColor' }}
                  className="text-muted-foreground"
                  tickFormatter={(value: number) => formatCompactReportValue(value, metricFormat)}
                />
                <Tooltip
                  cursor={{ fill: 'var(--muted)', fillOpacity: 0.35 }}
                  content={({ active, payload }) => {
                    const item = toTooltipItem(payload)
                    if (!active || !item?.payload?.bucket) {
                      return null
                    }
                    return (
                      <div className="rounded-lg border border-border bg-popover px-3 py-2 text-xs text-popover-foreground shadow-lg">
                        <div className="font-medium">
                          {formatDateVi(item.payload.bucket)}
                        </div>
                        <div className="tabular-nums">
                          {formatReportValue(item.payload.value, metricFormat)}
                        </div>
                      </div>
                    )
                  }}
                />
                {hoveredPoint && (
                  <ReferenceLine
                    x={hoveredPoint.bucket}
                    stroke="var(--muted-foreground)"
                    {...CROSSHAIR_LINE_PROPS}
                  />
                )}
                {hoveredPoint && (
                  <ReferenceLine
                    y={hoveredPoint.value}
                    stroke={hoveredColor}
                    {...CROSSHAIR_LINE_PROPS}
                  />
                )}
                <Bar dataKey="value" radius={[4, 4, 0, 0]} isAnimationActive={false}>
                  {points.map((point, index) => (
                    <Cell
                      key={point.bucket}
                      fill={
                        index === peakIndex ? 'var(--chart-3)' : 'var(--chart-1)'
                      }
                    />
                  ))}
                </Bar>
                {hoveredPoint && (
                  <ReferenceDot
                    x={hoveredPoint.bucket}
                    y={hoveredPoint.value}
                    r={0}
                    shape={(props) => (
                      <CrosshairMarker cx={props.cx} cy={props.cy} color={hoveredColor} />
                    )}
                  />
                )}
              </BarChart>
            </ResponsiveContainer>
          </div>
          <p className="text-xs text-muted-foreground">
            {summary}. Di chuột hoặc chạm vào cột để xem giá trị từng ngày.
          </p>
        </>
      )}

      {!daily.isLoading && !daily.isError && points.length >= 400 && (
        <p className="text-xs text-muted-foreground">
          Hệ thống chỉ giữ 400 ngày gần nhất cho biểu đồ; các ngày cũ hơn không hiển thị.
        </p>
      )}
    </section>
  )
}

function toFiniteNumber(value: unknown): number {
  const parsed = typeof value === 'number' ? value : Number(value)
  return Number.isFinite(parsed) ? parsed : 0
}
