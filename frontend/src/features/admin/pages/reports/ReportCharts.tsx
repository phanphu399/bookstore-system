import { useMemo, useState } from 'react'
import { Info } from 'lucide-react'
import {
  CartesianGrid,
  Legend,
  Line,
  LineChart,
  ReferenceLine,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import type { ReportColumn, ReportGranularity, ReportResponse } from '@/types/report.ts'
import { GRANULARITY_LABELS } from '@/types/report.ts'
import { CROSSHAIR_LINE_PROPS, resolveActiveIndex } from './report-crosshair.ts'
import { CrosshairMarker } from './ReportCrosshairMarker.tsx'
import { formatBucketLabel, formatDateVi, isValidIsoDate } from './report-dates.ts'
import { formatCompactReportValue, formatReportValue } from './report-format.ts'

type SeriesRow = Record<string, unknown> & { bucket?: string }

export interface ReportChartsProps {
  data: ReportResponse
}

interface ChartGroup {
  id: string
  unitLabel: string
  columns: ReportColumn[]
}

const PALETTE = [
  '#2563eb', // sapphire
  '#0d9488', // teal
  '#d97706', // amber
  '#7c3aed', // violet
  '#db2777', // rose
  '#0891b2', // cyan
]

function toNumericOrNull(value: unknown): number | null {
  if (value === null || value === undefined || value === '') {
    return null
  }
  const parsed = typeof value === 'number' ? value : Number(value)
  return Number.isFinite(parsed) ? parsed : null
}

function groupMetricsByUnit(metricColumns: ReportColumn[]): ChartGroup[] {
  const currencyCols = metricColumns.filter((c) => c.format === 'currency')
  const countCols = metricColumns.filter((c) => c.format === 'count' || !c.format)
  const ratioCols = metricColumns.filter(
    (c) => c.format === 'percent' || c.format === 'decimal' || c.format === 'rating',
  )

  const groups: ChartGroup[] = []
  if (currencyCols.length > 0) {
    groups.push({
      id: 'currency',
      unitLabel: 'Đơn vị: VND',
      columns: currencyCols,
    })
  }
  if (countCols.length > 0) {
    groups.push({
      id: 'count',
      unitLabel: 'Đơn vị: số lượng',
      columns: countCols,
    })
  }
  if (ratioCols.length > 0) {
    const allPercent = ratioCols.every((c) => c.format === 'percent')
    const allRating = ratioCols.every((c) => c.format === 'rating')
    groups.push({
      id: 'ratio',
      unitLabel: allPercent
        ? 'Đơn vị: %'
        : allRating
          ? 'Đơn vị: điểm (sao)'
          : 'Đơn vị: %, điểm hoặc TB',
      columns: ratioCols,
    })
  }
  return groups
}

function buildChartTitle(columns: ReportColumn[], granularity: ReportGranularity): string {
  const metricNames = columns.map((column) => column.label).join(', ')
  const granularityLabel = GRANULARITY_LABELS[granularity]?.toLowerCase() ?? ''
  return granularityLabel
    ? `Biểu đồ ${metricNames} ${granularityLabel}`
    : `Biểu đồ ${metricNames}`
}

interface CustomTooltipPayloadItem {
  dataKey?: string | number
  name?: string
  value?: number | null
  color?: string
}

function ReportChartTooltip({
  active,
  payload,
  label,
  columns,
}: {
  active?: boolean
  payload?: readonly CustomTooltipPayloadItem[]
  label?: string
  columns: ReportColumn[]
}) {
  if (!active || !payload || payload.length === 0) {
    return null
  }
  const formattedLabel = label && isValidIsoDate(label) ? formatDateVi(label) : (label ?? '')

  return (
    <div className="rounded-lg border border-border bg-popover px-3 py-2 text-xs text-popover-foreground shadow-md">
      <p className="mb-1.5 font-semibold text-foreground">{formattedLabel}</p>
      <ul className="space-y-1">
        {payload.map((entry) => {
          const key = String(entry.dataKey ?? '')
          const col = columns.find((c) => c.key === key)
          const displayName = col?.label ?? entry.name ?? key
          const formattedValue = formatReportValue(entry.value, col?.format)
          return (
            <li key={key} className="flex items-center justify-between gap-4">
              <span className="inline-flex items-center gap-1.5 text-muted-foreground">
                <span
                  className="h-2 w-2 rounded-full shrink-0"
                  style={{ backgroundColor: entry.color }}
                  aria-hidden="true"
                />
                <span>{displayName}</span>
              </span>
              <span className="font-semibold text-foreground tabular-nums">{formattedValue}</span>
            </li>
          )
        })}
      </ul>
    </div>
  )
}

/**
 * Biểu đồ xu hướng theo thời gian.
 *
 * Tách nhóm biểu đồ theo đơn vị (tiền tệ vs số lượng vs tỉ lệ) để không ép các thang đo
 * chênh lệch hàng triệu lần lên cùng một trục Y.
 */
export function ReportCharts({ data }: ReportChartsProps) {
  const [hovered, setHovered] = useState<{ groupId: string; index: number } | null>(null)
  const metricColumns = useMemo(
    () => data.columns.filter((column) => column.role === 'metric'),
    [data.columns],
  )

  const chartData = useMemo<SeriesRow[]>(
    () =>
      (data.series as SeriesRow[]).map((row) => {
        const next: SeriesRow = { bucket: String(row.bucket ?? '') }
        metricColumns.forEach((column) => {
          next[column.key] = toNumericOrNull(row[column.key])
        })
        return next
      }),
    [data.series, metricColumns],
  )

  const groups = useMemo(() => groupMetricsByUnit(metricColumns), [metricColumns])

  if (data.granularity === 'NONE') {
    return (
      <div className="flex items-start gap-2.5 rounded-xl border border-border bg-card p-4 text-sm text-muted-foreground">
        <Info className="mt-0.5 h-4 w-4 shrink-0 text-info" aria-hidden="true" />
        <div>
          <p className="font-medium text-foreground">Không hiển thị biểu đồ xu hướng</p>
          <p className="mt-0.5 text-xs">
            Báo cáo đang ở chế độ “{GRANULARITY_LABELS.NONE}”. Để xem diễn biến theo thời gian, hãy
            chọn độ mịn Theo ngày, Theo tuần hoặc Theo tháng trong phần Cấu hình nâng cao.
          </p>
        </div>
      </div>
    )
  }

  if (chartData.length === 0 || groups.length === 0) {
    return (
      <div className="rounded-xl border border-border bg-card p-4 text-sm text-muted-foreground">
        Chưa có điểm dữ liệu theo chuỗi thời gian trong khoảng đã chọn.
      </div>
    )
  }

  const showDots = chartData.length <= 3
  const singleChart = groups.length === 1
  const truncatedSeries = chartData.length >= 400

  return (
    <div className="space-y-2">
      <div className={singleChart ? 'grid grid-cols-1 gap-4' : 'grid grid-cols-1 gap-4 xl:grid-cols-2'}>
        {groups.map((group) => {
          const primaryFormat = group.columns[0]?.format
          const activeRow =
            hovered?.groupId === group.id ? chartData[hovered.index] : undefined
          const activeBucket = activeRow ? String(activeRow.bucket ?? '') : null
          return (
            <figure
              key={group.id}
              className="rounded-xl border border-border bg-card p-4 space-y-2"
            >
              <div className="h-[260px] w-full">
                <ResponsiveContainer width="100%" height="100%">
                  <LineChart
                    data={chartData}
                    margin={{ top: 8, right: 12, bottom: 0, left: 4 }}
                    onMouseMove={(state) => {
                      const idx = resolveActiveIndex(state, chartData.length)
                      setHovered(idx === null ? null : { groupId: group.id, index: idx })
                    }}
                    onMouseLeave={() => setHovered((prev) => (prev?.groupId === group.id ? null : prev))}
                  >
                    <CartesianGrid strokeDasharray="3 3" className="stroke-border" vertical={false} />
                    <XAxis
                      dataKey="bucket"
                      tick={{ fontSize: 11, fill: 'currentColor' }}
                      className="text-muted-foreground"
                      minTickGap={20}
                      tickFormatter={(val: string) => formatBucketLabel(val, data.granularity)}
                    />
                    <YAxis
                      tick={{ fontSize: 11, fill: 'currentColor' }}
                      className="text-muted-foreground"
                      width={60}
                      tickFormatter={(val: number) =>
                        formatCompactReportValue(val, primaryFormat)
                      }
                    />
                    <Tooltip
                      cursor={false}
                      content={({ active, payload, label }) => (
                        <ReportChartTooltip
                          active={active}
                          payload={payload as readonly CustomTooltipPayloadItem[] | undefined}
                          label={typeof label === 'string' ? label : String(label ?? '')}
                          columns={group.columns}
                        />
                      )}
                    />
                    {activeBucket && (
                      <ReferenceLine
                        x={activeBucket}
                        stroke="var(--muted-foreground)"
                        {...CROSSHAIR_LINE_PROPS}
                      />
                    )}
                    {activeRow &&
                      group.columns.map((column, index) => {
                        const yValue = activeRow[column.key]
                        if (typeof yValue !== 'number' || !Number.isFinite(yValue)) {
                          return null
                        }
                        return (
                          <ReferenceLine
                            key={`ref-y-${column.key}`}
                            y={yValue}
                            stroke={PALETTE[index % PALETTE.length]}
                            {...CROSSHAIR_LINE_PROPS}
                          />
                        )
                      })}
                    {group.columns.length > 1 && (
                      <Legend wrapperStyle={{ fontSize: 12 }} iconType="circle" iconSize={8} />
                    )}
                    {group.columns.map((column, index) => {
                      const color = PALETTE[index % PALETTE.length]
                      return (
                        <Line
                          key={column.key}
                          type="linear"
                          dataKey={column.key}
                          name={column.label}
                          stroke={color}
                          strokeWidth={2}
                          dot={showDots ? { r: 4, strokeWidth: 2 } : false}
                          activeDot={(props) => (
                            <CrosshairMarker cx={props.cx} cy={props.cy} color={color} />
                          )}
                          connectNulls={false}
                          isAnimationActive={false}
                        />
                      )
                    })}
                  </LineChart>
                </ResponsiveContainer>
              </div>

              <figcaption className="flex flex-wrap items-baseline justify-center gap-x-2 gap-y-0.5 pt-1 text-center">
                <h3 className="text-sm font-semibold text-foreground">
                  {buildChartTitle(group.columns, data.granularity)}
                </h3>
                <span className="text-xs text-muted-foreground">({group.unitLabel})</span>
              </figcaption>
            </figure>
          )
        })}
      </div>

      {truncatedSeries && (
        <p className="text-xs text-muted-foreground">
          Chuỗi thời gian giới hạn tối đa 400 mốc gần nhất để biểu đồ dễ đọc.
        </p>
      )}
    </div>
  )
}
