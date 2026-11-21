import { useState } from 'react'
import { HelpCircle, Info, Minus, TrendingDown, TrendingUp } from 'lucide-react'
import type { ReportColumn, ReportComparison, ReportResponse } from '@/types/report.ts'
import { AdminButton } from '@/features/admin/ui/AdminButton.tsx'
import { Tooltip } from '@/features/shared/ui/Tooltip.tsx'
import { cn } from '@/lib/utils.ts'
import { formatDateVi, periodIncludesToday, previousPeriod } from './report-dates.ts'
import { formatReportValue } from './report-format.ts'
import {
  computeComparisonDisplay,
  getMetricMeta,
  selectPriorityMetricKeys,
  type ComparisonTone,
} from './report-metrics.ts'

export interface ReportKpiStripProps {
  data: ReportResponse
}

const TONE_CLASSES: Record<ComparisonTone, string> = {
  favorable: 'text-emerald-700 dark:text-emerald-400',
  unfavorable: 'text-rose-700 dark:text-rose-400',
  neutral: 'text-muted-foreground',
}

function DirectionIcon({ direction }: { direction: 'up' | 'down' | 'flat' }) {
  if (direction === 'up') {
    return <TrendingUp className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
  }
  if (direction === 'down') {
    return <TrendingDown className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
  }
  return <Minus className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
}

/**
 * Hàng KPI nổi bật đặt phía trên biểu đồ.
 *
 * Luôn đọc giá trị từ `data.totals` (không cộng `rows`), hiển thị được ngay cả khi tắt
 * so sánh kỳ trước, và giải thích rõ nghiệp vụ từng chỉ số qua tooltip.
 */
export function ReportKpiStrip({ data }: ReportKpiStripProps) {
  const [showAll, setShowAll] = useState(false)

  const metricColumns = data.columns.filter((col) => col.role === 'metric')
  if (metricColumns.length === 0) {
    return null
  }

  const comparisonMap = new Map<string, ReportComparison>()
  data.comparison.forEach((item) => comparisonMap.set(item.key, item))

  const priorityKeys = selectPriorityMetricKeys(
    data.dataset,
    metricColumns.map((col) => col.key),
  )
  const prioritySet = new Set(priorityKeys)

  const orderedColumns: ReportColumn[] = [
    ...priorityKeys
      .map((key) => metricColumns.find((col) => col.key === key))
      .filter((col): col is ReportColumn => col !== undefined),
    ...metricColumns.filter((col) => !prioritySet.has(col.key)),
  ]

  const visibleColumns = showAll ? orderedColumns : orderedColumns.slice(0, 4)
  const hiddenCount = orderedColumns.length - visibleColumns.length

  const hasComparison = data.comparison.length > 0
  const prevRange = hasComparison ? previousPeriod(data.from, data.to) : null
  const includesToday = periodIncludesToday(data.from, data.to)

  return (
    <section aria-label="Chỉ số tổng quan" className="space-y-2.5">
      <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-muted-foreground">
        <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
          <span className="font-medium text-foreground">Tổng hợp toàn kỳ</span>
          {prevRange && (
            <span>
              Đối chiếu kỳ liền trước:{' '}
              <strong className="font-medium text-foreground">
                {formatDateVi(prevRange.from)} – {formatDateVi(prevRange.to)}
              </strong>{' '}
              ({prevRange.days} ngày)
            </span>
          )}
        </div>

        {orderedColumns.length > 4 && (
          <AdminButton
            type="button"
            variant="ghost"
            size="sm"
            onClick={() => setShowAll((prev) => !prev)}
          >
            {showAll ? 'Thu gọn chỉ số' : `Xem thêm ${hiddenCount} chỉ số`}
          </AdminButton>
        )}
      </div>

      {hasComparison && includesToday && (
        <div className="flex items-start gap-2 rounded-lg border border-border bg-muted/40 px-3 py-2 text-xs text-muted-foreground">
          <Info className="mt-0.5 h-3.5 w-3.5 shrink-0 text-info" aria-hidden="true" />
          <span>
            Kỳ hiện tại bao gồm hôm nay (ngày chưa kết thúc); số liệu đang đối chiếu với toàn bộ kỳ trước.
          </span>
        </div>
      )}

      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
        {visibleColumns.map((column) => {
          const rawTotal = data.totals?.[column.key]
          const hasTotal = rawTotal !== null && rawTotal !== undefined && rawTotal !== ''
          const comp = comparisonMap.get(column.key)
          const displayValue = hasTotal
            ? formatReportValue(rawTotal, column.format)
            : comp
              ? formatReportValue(comp.current, column.format)
              : '—'

          const meta = getMetricMeta(column.key)
          const compDisplay = comp ? computeComparisonDisplay(comp) : null

          return (
            <article
              key={column.key}
              className="rounded-xl border border-border bg-card p-4 flex flex-col justify-between gap-2"
            >
              <div className="flex items-start justify-between gap-2">
                <span className="text-xs font-medium text-muted-foreground leading-snug">
                  {column.label}
                </span>
                {meta.description && (
                  <Tooltip
                    content={meta.description}
                    ariaLabel={`Giải thích chỉ số ${column.label}`}
                    side="bottom"
                  >
                    <HelpCircle className="h-3.5 w-3.5 text-muted-foreground hover:text-foreground shrink-0" />
                  </Tooltip>
                )}
              </div>

              <p className="text-xl font-semibold tracking-tight text-foreground tabular-nums">
                {displayValue}
              </p>

              {compDisplay ? (
                <div className="space-y-0.5 text-xs">
                  <p className={cn('inline-flex items-center gap-1 font-medium tabular-nums', TONE_CLASSES[compDisplay.tone])}>
                    <DirectionIcon direction={compDisplay.direction} />
                    <span>{compDisplay.primaryText}</span>
                  </p>
                  <p className="text-muted-foreground tabular-nums">{compDisplay.secondaryText}</p>
                </div>
              ) : (
                <p className="text-xs text-muted-foreground">
                  {data.dataset === 'inventory'
                    ? 'Số liệu hiện tại của nhóm đã lọc'
                    : 'Tổng hợp từ toàn bộ phạm vi lọc'}
                </p>
              )}
            </article>
          )
        })}
      </div>
    </section>
  )
}
