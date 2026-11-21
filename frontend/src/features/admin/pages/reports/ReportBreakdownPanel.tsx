import { useEffect, useMemo, useState } from 'react'
import { Info, Layers } from 'lucide-react'
import type { ReportDatasetCatalog, ReportQueryRequest } from '@/types/report.ts'
import { AdminButton } from '@/features/admin/ui/AdminButton.tsx'
import { Select } from '@/features/shared/ui/Select.tsx'
import { Skeleton } from '@/features/shared/ui/Skeleton.tsx'
import { formatReportValue } from './report-format.ts'
import { getQuickBreakdownDimensions, isAdditiveMetric } from './report-metrics.ts'
import { useReportQuery } from './useReportQuery.ts'

export interface ReportBreakdownPanelProps {
  dataset: ReportDatasetCatalog
  applied: ReportQueryRequest
}

const TIME_DIMENSIONS = new Set(['date', 'month'])
const GEO_DIMENSIONS = new Set(['province', 'district'])
const MAX_SEGMENTS = 10

function toNumber(value: unknown): number {
  if (typeof value === 'number') {
    return Number.isFinite(value) ? value : 0
  }
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : 0
}

/**
 * Phân tích theo nhóm (Segment Breakdown) dùng đúng chiều và bộ lọc thật từ catalog.
 *
 * Tái sử dụng `applied.dataset`, `applied.from`, `applied.to` và `applied.filterGroups`
 * với truy vấn độc lập (granularity = NONE, top 10 theo chỉ số đang chọn).
 */
export function ReportBreakdownPanel({ dataset, applied }: ReportBreakdownPanelProps) {
  const quickDimKeys = useMemo(() => getQuickBreakdownDimensions(dataset), [dataset])
  const allNonTimeDimensions = useMemo(
    () => dataset.dimensions.filter((d) => !TIME_DIMENSIONS.has(d.key)),
    [dataset.dimensions],
  )

  const [selectedDim, setSelectedDim] = useState<string>(() => quickDimKeys[0] ?? '')
  const [selectedMetric, setSelectedMetric] = useState<string>(() => applied.metrics[0] ?? '')

  // Đồng bộ khi đổi dataset hoặc khi bộ chỉ số đang áp dụng thay đổi.
  useEffect(() => {
    const validDim = allNonTimeDimensions.some((d) => d.key === selectedDim)
    if (!validDim) {
      setSelectedDim(quickDimKeys[0] ?? allNonTimeDimensions[0]?.key ?? '')
    }
  }, [allNonTimeDimensions, quickDimKeys, selectedDim])

  useEffect(() => {
    if (!applied.metrics.includes(selectedMetric)) {
      setSelectedMetric(applied.metrics[0] ?? dataset.defaultMetrics[0] ?? '')
    }
  }, [applied.metrics, dataset.defaultMetrics, selectedMetric])

  const breakdownRequest = useMemo<ReportQueryRequest>(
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
      limit: MAX_SEGMENTS,
    }),
    [applied.dataset, applied.from, applied.to, applied.filterGroups, selectedDim, selectedMetric],
  )

  const enabled = Boolean(selectedDim && selectedMetric)
  const breakdown = useReportQuery(breakdownRequest, enabled)

  if (allNonTimeDimensions.length === 0) {
    return null
  }

  const metricMeta = dataset.metrics.find((m) => m.key === selectedMetric)
  const metricFormat = metricMeta?.format
  const additive = isAdditiveMetric(selectedMetric, metricFormat)
  const rows = breakdown.data?.rows ?? []
  const totalValue = toNumber(breakdown.data?.totals?.[selectedMetric])
  const maxRowValue = rows.reduce((max, row) => Math.max(max, toNumber(row[selectedMetric])), 0)

  const showGeoCaveat =
    GEO_DIMENSIONS.has(selectedDim) &&
    ['sales', 'products', 'customers', 'reviews', 'vouchers'].includes(dataset.key)

  return (
    <section
      aria-label="Phân tích theo nhóm"
      className="rounded-xl border border-border bg-card p-4 space-y-3"
    >
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <Layers className="h-4 w-4 text-muted-foreground" aria-hidden="true" />
          <h3 className="text-sm font-semibold text-foreground">Phân tích theo nhóm (Top {MAX_SEGMENTS})</h3>
        </div>

        {applied.metrics.length > 1 && (
          <Select
            wrapperClassName="w-48"
            aria-label="Chỉ số phân tích nhóm"
            value={selectedMetric}
            onChange={(event) => setSelectedMetric(event.target.value)}
          >
            {applied.metrics.map((key) => {
              const label = dataset.metrics.find((m) => m.key === key)?.label ?? key
              return (
                <option key={key} value={key}>
                  {label}
                </option>
              )
            })}
          </Select>
        )}
      </div>

      <div className="flex flex-wrap items-center gap-1.5" role="group" aria-label="Chọn chiều phân tích">
        {quickDimKeys.map((key) => {
          const dim = dataset.dimensions.find((d) => d.key === key)
          if (!dim) return null
          const active = selectedDim === key
          return (
            <AdminButton
              key={key}
              type="button"
              size="sm"
              variant={active ? 'default' : 'outline'}
              onClick={() => setSelectedDim(key)}
            >
              {dim.label}
            </AdminButton>
          )
        })}

        {allNonTimeDimensions.length > quickDimKeys.length && (
          <Select
            wrapperClassName="w-44"
            aria-label="Chiều phân tích khác"
            value={quickDimKeys.includes(selectedDim) ? '' : selectedDim}
            onChange={(event) => {
              if (event.target.value) {
                setSelectedDim(event.target.value)
              }
            }}
          >
            <option value="">Chiều khác…</option>
            {allNonTimeDimensions
              .filter((d) => !quickDimKeys.includes(d.key))
              .map((d) => (
                <option key={d.key} value={d.key}>
                  {d.label}
                </option>
              ))}
          </Select>
        )}
      </div>

      {showGeoCaveat && (
        <div className="flex items-start gap-2 rounded-lg border border-border bg-muted/40 px-3 py-2 text-xs text-muted-foreground">
          <Info className="mt-0.5 h-3.5 w-3.5 shrink-0 text-info" aria-hidden="true" />
          <span>
            Địa bàn lấy từ địa chỉ mặc định hiện tại của khách hàng, không phải địa chỉ giao hàng
            lịch sử tại thời điểm đặt đơn.
          </span>
        </div>
      )}

      {breakdown.isLoading ? (
        <div className="space-y-2 py-2">
          {Array.from({ length: 5 }).map((_, idx) => (
            <Skeleton key={idx} className="h-8 w-full rounded-md" />
          ))}
        </div>
      ) : breakdown.isError ? (
        <div className="rounded-lg border border-destructive/30 bg-destructive/5 p-3 text-xs text-destructive">
          Không tải được phân tích nhóm.{' '}
          <button
            type="button"
            className="underline font-medium"
            onClick={() => breakdown.refetch()}
          >
            Thử lại
          </button>
        </div>
      ) : rows.length === 0 ? (
        <p className="py-6 text-center text-sm text-muted-foreground">
          Không có dữ liệu phân nhóm trong phạm vi đang chọn.
        </p>
      ) : (
        <div className="space-y-2.5">
          {rows.map((row, index) => {
            const rawLabel = row[selectedDim]
            const labelText =
              rawLabel === null || rawLabel === undefined || String(rawLabel).trim() === ''
                ? '(Chưa xác định)'
                : String(rawLabel)
            const val = toNumber(row[selectedMetric])
            const barWidth = maxRowValue > 0 ? Math.max((val / maxRowValue) * 100, val > 0 ? 2 : 0) : 0
            const sharePct =
              additive && totalValue > 0 ? Math.round((val / totalValue) * 1000) / 10 : null

            return (
              <div key={`${labelText}-${index}`} className="space-y-1">
                <div className="flex items-baseline justify-between gap-3 text-xs">
                  <span
                    className="min-w-0 truncate font-medium text-foreground"
                    title={labelText}
                  >
                    {index + 1}. {labelText}
                  </span>
                  <span className="shrink-0 font-semibold text-foreground tabular-nums">
                    {formatReportValue(row[selectedMetric], metricFormat)}
                    {sharePct !== null && (
                      <span className="ml-1.5 font-normal text-muted-foreground">
                        ({sharePct.toLocaleString('vi-VN')}%)
                      </span>
                    )}
                  </span>
                </div>
                <div className="h-2 w-full overflow-hidden rounded-full bg-muted">
                  <div
                    className="h-full rounded-full bg-primary transition-[width] duration-300"
                    style={{ width: `${Math.min(100, barWidth)}%` }}
                  />
                </div>
              </div>
            )
          })}

          {breakdown.data?.truncated && (
            <p className="pt-1 text-xs text-muted-foreground">
              Chỉ hiển thị {MAX_SEGMENTS} nhóm đứng đầu theo {metricMeta?.label ?? selectedMetric}.
              {additive && totalValue > 0 && (
                <> Tổng toàn kỳ: {formatReportValue(totalValue, metricFormat)}.</>
              )}
            </p>
          )}
        </div>
      )}
    </section>
  )
}
