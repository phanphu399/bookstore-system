import { useEffect, useMemo, useState } from 'react'
import { ChartPie } from 'lucide-react'
import { Cell, Pie, PieChart, ResponsiveContainer, Tooltip } from 'recharts'
import type { ReportDatasetCatalog, ReportMetricFormat, ReportQueryRequest } from '@/types/report.ts'
import { Select } from '@/features/shared/ui/Select.tsx'
import { Skeleton } from '@/features/shared/ui/Skeleton.tsx'
import { formatReportValue } from './report-format.ts'
import { getQuickBreakdownDimensions, isAdditiveMetric } from './report-metrics.ts'
import {
  buildPieSlices,
  PIE_OTHER_LABEL,
  pieSharePercent,
  type PieSliceData,
} from './report-pie.ts'
import { useReportQuery } from './useReportQuery.ts'

export interface ReportPieChartProps {
  dataset: ReportDatasetCatalog
  applied: ReportQueryRequest
}

const TIME_DIMENSIONS = new Set(['date', 'month'])
const MAX_SLICES = 10

/** Token màu từ index.css — tự đổi theo light/dark, không hardcode hex trong component. */
const SLICE_COLORS = [
  'var(--chart-1)',
  'var(--chart-2)',
  'var(--chart-3)',
  'var(--chart-4)',
  'var(--chart-5)',
  'var(--chart-6)',
]

function toFiniteNumber(value: unknown): number {
  const parsed = typeof value === 'number' ? value : Number(value)
  return Number.isFinite(parsed) ? parsed : 0
}

function sliceColor(slice: PieSliceData, index: number): string {
  return slice.name === PIE_OTHER_LABEL
    ? 'var(--chart-other)'
    : (SLICE_COLORS[index % SLICE_COLORS.length] ?? 'var(--chart-other)')
}

interface PieTooltipItem {
  name?: string
  value?: number | string
}

/** Recharts gửi payload dạng unknown ở ranh giới; thu hẹp thay vì ép kiểu. */
function toTooltipItems(value: unknown): readonly PieTooltipItem[] {
  if (!Array.isArray(value)) {
    return []
  }
  return value.filter(
    (item): item is PieTooltipItem =>
      typeof item === 'object' && item !== null && 'name' in item && 'value' in item,
  )
}

function PieTooltip({
  active,
  items,
  format,
}: {
  active?: boolean
  items: readonly PieTooltipItem[]
  format?: ReportMetricFormat | null
}) {
  const item = items[0]
  if (!active || !item) {
    return null
  }
  return (
    <div
      className="rounded-lg border border-border bg-popover px-3 py-2 text-xs text-popover-foreground shadow-lg"
    >
      <div className="font-medium">{String(item.name ?? '')}</div>
      <div className="tabular-nums">{formatReportValue(item.value, format)}</div>
    </div>
  )
}

/**
 * Biểu đồ tròn thể hiện cơ cấu của một chỉ số cộng dồn theo một chiều phân nhóm.
 * Dùng chung bộ lọc/khoảng thời gian với báo cáo đang áp dụng và truy vấn độc lập
 * `granularity: NONE`, giống bảng phân nhóm để hai phần luôn đối chiếu được nhau.
 */
export function ReportPieChart({ dataset, applied }: ReportPieChartProps) {
  const quickDimKeys = useMemo(() => getQuickBreakdownDimensions(dataset), [dataset])
  const allNonTimeDimensions = useMemo(
    () => dataset.dimensions.filter((d) => !TIME_DIMENSIONS.has(d.key)),
    [dataset.dimensions],
  )
  const additiveMetrics = useMemo(
    () =>
      applied.metrics.filter((key) =>
        isAdditiveMetric(key, dataset.metrics.find((m) => m.key === key)?.format),
      ),
    [applied.metrics, dataset.metrics],
  )

  const [selectedDim, setSelectedDim] = useState<string>(() => quickDimKeys[0] ?? '')
  const [selectedMetric, setSelectedMetric] = useState<string>(() => additiveMetrics[0] ?? '')

  useEffect(() => {
    if (!allNonTimeDimensions.some((d) => d.key === selectedDim)) {
      setSelectedDim(quickDimKeys[0] ?? allNonTimeDimensions[0]?.key ?? '')
    }
  }, [allNonTimeDimensions, quickDimKeys, selectedDim])

  useEffect(() => {
    if (!additiveMetrics.includes(selectedMetric)) {
      setSelectedMetric(additiveMetrics[0] ?? '')
    }
  }, [additiveMetrics, selectedMetric])

  const pieRequest = useMemo<ReportQueryRequest>(
    () => ({
      dataset: applied.dataset,
      from: applied.from,
      to: applied.to,
      granularity: 'NONE',
      dimensions: selectedDim ? [selectedDim] : [],
      metrics: selectedMetric ? [selectedMetric] : [],
      filterGroups: applied.filterGroups,
      sortMetric: selectedMetric || undefined,
      sortDesc: true,
      compare: false,
      limit: MAX_SLICES,
    }),
    [applied.dataset, applied.from, applied.to, applied.filterGroups, selectedDim, selectedMetric],
  )

  const enabled = Boolean(selectedDim && selectedMetric)
  const pie = useReportQuery(pieRequest, enabled)

  const total = toFiniteNumber(pie.data?.totals?.[selectedMetric])
  const slices = useMemo(
    () =>
      buildPieSlices({
        rows: pie.data?.rows ?? [],
        dimension: selectedDim,
        metric: selectedMetric,
        total,
        truncated: Boolean(pie.data?.truncated),
      }),
    [pie.data, selectedDim, selectedMetric, total],
  )

  if (additiveMetrics.length === 0 || allNonTimeDimensions.length === 0) {
    return null
  }

  const metricLabel = dataset.metrics.find((m) => m.key === selectedMetric)?.label ?? selectedMetric
  const dimensionLabel = dataset.dimensions.find((d) => d.key === selectedDim)?.label ?? selectedDim
  const metricFormat = dataset.metrics.find((m) => m.key === selectedMetric)?.format
  const summary =
    `Cơ cấu ${metricLabel} theo ${dimensionLabel}: ` +
    slices
      .slice(0, 5)
      .map((slice) => {
        const share = pieSharePercent(slice.value, total)
        return `${slice.name} ${formatReportValue(slice.value, metricFormat)}${share === null ? '' : `, ${share}%`}`
      })
      .join('; ')

  return (
    <section
      aria-label="Biểu đồ tròn cơ cấu theo nhóm"
      className="rounded-xl border border-border bg-card p-4 space-y-3"
    >
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <ChartPie className="h-4 w-4 text-muted-foreground" aria-hidden="true" />
          <h3 className="text-sm font-semibold text-foreground">
            Biểu đồ tròn: cơ cấu theo nhóm
          </h3>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <Select
            wrapperClassName="w-44"
            aria-label="Chiều biểu đồ tròn"
            value={selectedDim}
            onChange={(event) => setSelectedDim(event.target.value)}
          >
            {allNonTimeDimensions.map((dim) => (
              <option key={dim.key} value={dim.key}>
                {dim.label}
              </option>
            ))}
          </Select>
          {additiveMetrics.length > 1 && (
            <Select
              wrapperClassName="w-44"
              aria-label="Chỉ số biểu đồ tròn"
              value={selectedMetric}
              onChange={(event) => setSelectedMetric(event.target.value)}
            >
              {additiveMetrics.map((key) => (
                <option key={key} value={key}>
                  {dataset.metrics.find((m) => m.key === key)?.label ?? key}
                </option>
              ))}
            </Select>
          )}
        </div>
      </div>

      {pie.isLoading ? (
        <div className="grid gap-4 sm:grid-cols-[minmax(0,240px)_1fr]">
          <Skeleton className="mx-auto size-48 rounded-full" />
          <div className="space-y-2">
            {Array.from({ length: 5 }).map((_, idx) => (
              <Skeleton key={idx} className="h-7 w-full rounded-md" />
            ))}
          </div>
        </div>
      ) : pie.isError ? (
        <div className="rounded-lg border border-destructive/30 bg-destructive/5 p-3 text-xs text-destructive">
          Không tải được biểu đồ tròn.{' '}
          <button type="button" className="underline font-medium" onClick={() => pie.refetch()}>
            Thử lại
          </button>
        </div>
      ) : slices.length === 0 ? (
        <p className="py-6 text-center text-sm text-muted-foreground">
          Không có giá trị dương để hiển thị biểu đồ tròn trong phạm vi đang chọn.
        </p>
      ) : (
        <div className="grid gap-4 sm:grid-cols-[minmax(0,260px)_1fr] sm:items-center">
          <div role="img" aria-label={summary} className="h-[260px] w-full">
            <ResponsiveContainer width="100%" height="100%">
              <PieChart>
                <Pie
                  data={slices}
                  dataKey="value"
                  nameKey="name"
                  cx="50%"
                  cy="50%"
                  innerRadius="56%"
                  outerRadius="82%"
                  paddingAngle={2}
                  stroke="var(--card)"
                  strokeWidth={2}
                  isAnimationActive={false}
                >
                  {slices.map((slice, index) => (
                    <Cell key={`${slice.name}-${index}`} fill={sliceColor(slice, index)} />
                  ))}
                </Pie>
                <Tooltip
                  content={({ active, payload }) => (
                    <PieTooltip
                      active={active}
                      items={toTooltipItems(payload)}
                      format={metricFormat}
                    />
                  )}
                />
                <text x="50%" y="47%" textAnchor="middle" className="fill-muted-foreground text-[11px]">
                  Tổng
                </text>
                <text
                  x="50%"
                  y="58%"
                  textAnchor="middle"
                  className="fill-foreground text-sm font-semibold"
                >
                  {formatReportValue(total, metricFormat)}
                </text>
              </PieChart>
            </ResponsiveContainer>
          </div>

          <ul className="space-y-2">
            {slices.map((slice, index) => {
              const share = pieSharePercent(slice.value, total)
              return (
                <li key={`${slice.name}-${index}`} className="flex items-center gap-2 text-xs">
                  <span
                    className="size-2.5 shrink-0 rounded-full"
                    style={{ backgroundColor: sliceColor(slice, index) }}
                    aria-hidden="true"
                  />
                  <span className="min-w-0 flex-1 truncate text-foreground" title={slice.name}>
                    {slice.name}
                  </span>
                  <span className="shrink-0 font-medium tabular-nums text-foreground">
                    {formatReportValue(slice.value, metricFormat)}
                  </span>
                  {share !== null && (
                    <span className="w-12 shrink-0 text-right tabular-nums text-muted-foreground">
                      {share.toLocaleString('vi-VN')}%
                    </span>
                  )}
                </li>
              )
            })}
          </ul>
        </div>
      )}

      {!pie.isLoading && !pie.isError && slices.length > 0 && pie.data?.truncated && (
        <p className="text-xs text-muted-foreground">
          Chỉ hiển thị {MAX_SLICES} nhóm đứng đầu theo {metricLabel}; các nhóm còn lại được gộp
          vào &ldquo;{PIE_OTHER_LABEL}&rdquo;.
        </p>
      )}
    </section>
  )
}
