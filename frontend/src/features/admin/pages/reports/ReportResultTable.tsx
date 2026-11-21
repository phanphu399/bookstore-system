import { useState } from 'react'
import { ArrowDown, ArrowUp, ArrowUpDown } from 'lucide-react'
import type { ReportColumn, ReportResponse } from '@/types/report.ts'
import { formatDateTime } from '@/lib/format.ts'
import { Badge } from '@/features/shared/ui/Badge.tsx'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/features/shared/ui/Table.tsx'
import { cn } from '@/lib/utils.ts'
import { formatBucketLabel, isValidIsoDate } from './report-dates.ts'
import { formatCell, formatReportValue } from './report-format.ts'

export interface ReportResultTableProps {
  data: ReportResponse
  /** Server đã sắp xếp theo `sortMetric`; bảng cho phép đổi và chạy lại trên cấu hình đang áp dụng. */
  onSort: (metric: string) => void
  sortMetric?: string | null
  sortDesc?: boolean | null
}

/** Bảng dữ liệu chi tiết: dòng dữ liệu, dòng tổng cộng, bộ lọc đang áp dụng và cảnh báo giới hạn. */
export function ReportResultTable({ data, onSort, sortMetric, sortDesc }: ReportResultTableProps) {
  const [showFilters, setShowFilters] = useState(false)
  const hasTotals = Object.keys(data.totals ?? {}).length > 0

  return (
    <section aria-label="Bảng dữ liệu chi tiết" className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h3 className="text-sm font-semibold text-foreground">Bảng dữ liệu chi tiết</h3>
        {data.appliedFilters.length > 0 && (
          <button
            type="button"
            className="text-xs font-medium text-primary hover:underline"
            onClick={() => setShowFilters((previous) => !previous)}
            aria-expanded={showFilters}
          >
            {showFilters ? 'Ẩn' : 'Xem'} điều kiện đang áp dụng ({data.appliedFilters.length})
          </button>
        )}
      </div>

      {showFilters && data.appliedFilters.length > 0 && (
        <div className="rounded-xl border border-border bg-card p-3">
          <ul className="space-y-1 text-xs text-muted-foreground">
            {data.appliedFilters.map((filter, idx) => (
              <li key={`${filter.field}-${filter.operator}-${idx}`}>{filter.describe}</li>
            ))}
          </ul>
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
                    <TableHead
                      key={column.key}
                      className={cn(
                        sortable ? 'text-right' : 'text-left',
                        'whitespace-nowrap',
                      )}
                    >
                      {sortable ? (
                        <button
                          type="button"
                          className="inline-flex items-center justify-end gap-1 font-medium hover:text-foreground focus-visible:outline-none focus-visible:underline"
                          onClick={() => onSort(column.key)}
                        >
                          <span>{column.label}</span>
                          {active ? (
                            sortDesc ? (
                              <ArrowDown className="h-3.5 w-3.5" aria-hidden="true" />
                            ) : (
                              <ArrowUp className="h-3.5 w-3.5" aria-hidden="true" />
                            )
                          ) : (
                            <ArrowUpDown className="h-3.5 w-3.5 opacity-50" aria-hidden="true" />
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
                  {data.columns.map((column) => {
                    const raw = row[column.key]
                    const isBucket = column.key === 'bucket'
                    const display =
                      isBucket && typeof raw === 'string' && isValidIsoDate(raw)
                        ? formatBucketLabel(raw, data.granularity)
                        : column.role === 'dimension' && (raw === null || raw === undefined || raw === '')
                          ? '(Chưa xác định)'
                          : formatCell(row, column)

                    return (
                      <TableCell
                        key={column.key}
                        className={cn(
                          'whitespace-nowrap',
                          column.role === 'metric' && 'text-right font-medium tabular-nums',
                          column.role === 'dimension' &&
                            (raw === null || raw === undefined || raw === '') &&
                            'text-muted-foreground italic',
                        )}
                      >
                        {display}
                      </TableCell>
                    )
                  })}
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
          {data.rows.length.toLocaleString('vi-VN')} dòng · Dữ liệu lúc {formatDateTime(data.generatedAt)}
        </span>
        {data.truncated && (
          <Badge variant="warning">Đã cắt bớt dòng — giới hạn số dòng của báo cáo</Badge>
        )}
      </div>
    </section>
  )
}
