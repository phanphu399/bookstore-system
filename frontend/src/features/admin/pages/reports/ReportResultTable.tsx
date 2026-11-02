import { useState } from 'react'
import { ArrowDown, ArrowUp, ArrowUpDown } from 'lucide-react'
import type { ReportColumn, ReportResponse } from '@/types/report.ts'
import { formatDateTime } from '@/lib/format.ts'
import { Badge } from '@/features/shared/ui/Badge.tsx'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/features/shared/ui/Table.tsx'
import { cn } from '@/lib/utils.ts'
import { formatCell, formatReportValue } from './report-format.ts'

export interface ReportResultTableProps {
  data: ReportResponse
  /** Server đã sắp xếp theo `sortMetric`; bảng cho phép đổi và chạy lại. */
  onSort: (metric: string) => void
  sortMetric?: string | null
  sortDesc?: boolean | null
}

function changeText(percent: number | null): { text: string; className: string } {
  if (percent == null) {
    return { text: '—', className: 'text-muted-foreground' }
  }
  const rounded = Math.round(percent * 10) / 10
  if (rounded > 0) {
    return { text: `▲ ${rounded}%`, className: 'text-success' }
  }
  if (rounded < 0) {
    return { text: `▼ ${Math.abs(rounded)}%`, className: 'text-destructive' }
  }
  return { text: '0%', className: 'text-muted-foreground' }
}

/** Bảng kết quả: dòng dữ liệu, dòng tổng cộng và đối chiếu kỳ liền trước. */
export function ReportResultTable({ data, onSort, sortMetric, sortDesc }: ReportResultTableProps) {
  const [showFilters, setShowFilters] = useState(false)
  const hasTotals = Object.keys(data.totals ?? {}).length > 0
  const hasComparison = data.comparison.length > 0

  return (
    <div className="space-y-4">
      {hasComparison && (
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4">
          {data.comparison.map((item) => {
            const change = changeText(item.changePercent)
            return (
              <div key={item.key} className="rounded-xl border border-border bg-card p-4">
                <p className="truncate text-xs text-muted-foreground" title={item.label}>
                  {item.label}
                </p>
                <p className="mt-1 text-lg font-semibold text-foreground">
                  {formatReportValue(item.current, item.format)}
                </p>
                <p className={cn('mt-0.5 text-xs font-medium', change.className)}>
                  {change.text} · kỳ trước {formatReportValue(item.previous, item.format)}
                </p>
              </div>
            )
          })}
        </div>
      )}

      {data.appliedFilters.length > 0 && (
        <div className="rounded-xl border border-border bg-card p-3">
          <button
            type="button"
            className="text-sm font-medium text-foreground"
            onClick={() => setShowFilters((previous) => !previous)}
          >
            {showFilters ? 'Ẩn' : 'Xem'} điều kiện đang áp dụng ({data.appliedFilters.length})
          </button>
          {showFilters && (
            <ul className="mt-2 space-y-1 text-sm text-muted-foreground">
              {data.appliedFilters.map((filter) => (
                <li key={`${filter.field}-${filter.operator}`}>
                  {filter.describe}
                </li>
              ))}
            </ul>
          )}
        </div>
      )}

      <div className="overflow-hidden rounded-xl border border-border bg-card">
        <div className="max-h-[62vh] overflow-auto">
          <Table>
            <TableHeader>
              <TableRow>
                {data.columns.map((column: ReportColumn) => {
                  const sortable = column.role === 'metric'
                  const active = sortMetric === column.key
                  return (
                    <TableHead key={column.key} className={sortable ? 'cursor-pointer' : undefined}>
                      {sortable ? (
                        <button
                          type="button"
                          className="inline-flex items-center gap-1 hover:text-foreground"
                          onClick={() => onSort(column.key)}
                        >
                          {column.label}
                          {active ? (
                            sortDesc ? (
                              <ArrowDown className="h-3.5 w-3.5" />
                            ) : (
                              <ArrowUp className="h-3.5 w-3.5" />
                            )
                          ) : (
                            <ArrowUpDown className="h-3.5 w-3.5 opacity-50" />
                          )}
                        </button>
                      ) : (
                        column.label
                      )}
                    </TableHead>
                  )
                })}
              </TableRow>
            </TableHeader>
            <TableBody>
              {data.rows.map((row, index) => (
                <TableRow key={index}>
                  {data.columns.map((column) => (
                    <TableCell
                      key={column.key}
                      className={cn(
                        'whitespace-nowrap',
                        column.role === 'metric' && 'text-right font-medium tabular-nums',
                      )}
                    >
                      {formatCell(row, column)}
                    </TableCell>
                  ))}
                </TableRow>
              ))}
              {hasTotals && (
                <TableRow className="bg-muted/50 font-semibold">
                  {data.columns.map((column, index) => (
                    <TableCell
                      key={column.key}
                      className={cn(
                        'whitespace-nowrap',
                        column.role === 'metric' ? 'text-right tabular-nums' : 'text-left',
                      )}
                    >
                      {index === 0
                        ? 'TỔNG CỘNG'
                        : column.role === 'metric'
                          ? formatReportValue(data.totals[column.key], column.format)
                          : ''}
                    </TableCell>
                  ))}
                </TableRow>
              )}
            </TableBody>
          </Table>
        </div>
      </div>

      <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-muted-foreground">
        <span>
          {data.rows.length} dòng · Sinh lúc {formatDateTime(data.generatedAt)}
        </span>
        {data.truncated && (
          <Badge variant="warning">Đã cắt bớt dòng — giới hạn số dòng của báo cáo</Badge>
        )}
      </div>
    </div>
  )
}