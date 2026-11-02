import { useMemo } from 'react'
import {
  Bar,
  BarChart,
  CartesianGrid,
  Legend,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import type { ReportResponse } from '@/types/report.ts'
import { formatReportValue } from './report-format.ts'

/** Series gốc có cột `bucket`; các chỉ số còn lại lấy theo key trong `columns`. */
type SeriesRow = Record<string, unknown> & { bucket?: string }

export interface ReportChartsProps {
  data: ReportResponse
}

/** `currency` ngắn gọn cho trục Y vì nhãn tiền tố dài làm méo biểu đồ. */
function axisFormatter(value: number): string {
  if (Math.abs(value) >= 1_000_000_000) {
    return `${(value / 1_000_000_000).toLocaleString('vi-VN', { maximumFractionDigits: 1 })} tỷ`
  }
  if (Math.abs(value) >= 1_000_000) {
    return `${(value / 1_000_000).toLocaleString('vi-VN', { maximumFractionDigits: 1 })} tr`
  }
  if (Math.abs(value) >= 1_000) {
    return `${(value / 1_000).toLocaleString('vi-VN', { maximumFractionDigits: 1 })}k`
  }
  return value.toLocaleString('vi-VN')
}

/** recharts cần giá trị số thuần, không nhận chuỗi đã định dạng. */
function toNumber(value: unknown): number {
  if (typeof value === 'number') {
    return value
  }
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : 0
}

/**
 * Biểu đồ theo chuỗi thời gian.
 *
 * Có tối đa 8 chỉ số nhưng đưa hết vào một biểu đồ sẽ khó đọc: 4 chỉ số đầu vẽ đường,
 * phần còn lại vẽ cột chồng lên nhau nên vẫn đọc được. Người dùng muốn phân tích sâu
 * thì xem bảng số bên dưới.
 */
export function ReportCharts({ data }: ReportChartsProps) {
  const metricColumns = useMemo(
    () => data.columns.filter((column) => column.role === 'metric'),
    [data.columns],
  )

  const chartData = useMemo<SeriesRow[]>(
    () =>
      (data.series as SeriesRow[]).map((row) => {
        const next: SeriesRow = { bucket: String(row.bucket ?? '') }
        metricColumns.forEach((column) => {
          next[column.key] = toNumber(row[column.key])
        })
        return next
      }),
    [data.series, metricColumns],
  )

  if (chartData.length === 0 || metricColumns.length === 0) {
    return null
  }

  const lineColumns = metricColumns.slice(0, 4)
  const barColumns = metricColumns.slice(4)
  const height = metricColumns.length > 3 ? 320 : 260

  return (
    <div className="grid gap-4 xl:grid-cols-2">
      {lineColumns.length > 0 && (
        <div className="h-[300px] w-full rounded-xl border border-border bg-card p-3">
          <ResponsiveContainer width="100%" height="100%">
            <LineChart data={chartData} margin={{ top: 8, right: 12, bottom: 0, left: 0 }}>
              <CartesianGrid strokeDasharray="3 3" className="stroke-border" vertical={false} />
              <XAxis dataKey="bucket" tick={{ fontSize: 11 }} minTickGap={16} />
              <YAxis tick={{ fontSize: 11 }} width={56} tickFormatter={axisFormatter} />
              <Tooltip
                formatter={(value, name) => [
                  formatReportValue(toNumber(value), metricColumns.find((column) => column.key === name)?.format),
                  metricColumns.find((column) => column.key === name)?.label ?? name,
                ]}
                contentStyle={{ fontSize: 12, borderRadius: 8 }}
              />
              {lineColumns.length > 1 && (
                <Legend wrapperStyle={{ fontSize: 12 }} iconType="circle" iconSize={8} />
              )}
              {lineColumns.map((column, index) => (
                <Line
                  key={column.key}
                  type="monotone"
                  dataKey={column.key}
                  name={column.label}
                  stroke={PALETTE[index % PALETTE.length]}
                  strokeWidth={2}
                  dot={false}
                  activeDot={{ r: 3 }}
                  isAnimationActive={false}
                />
              ))}
            </LineChart>
          </ResponsiveContainer>
        </div>
      )}

      {barColumns.length > 0 && (
        <div style={{ height }} className="w-full rounded-xl border border-border bg-card p-3">
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={chartData} margin={{ top: 8, right: 12, bottom: 0, left: 0 }}>
              <CartesianGrid strokeDasharray="3 3" className="stroke-border" vertical={false} />
              <XAxis dataKey="bucket" tick={{ fontSize: 11 }} minTickGap={16} />
              <YAxis tick={{ fontSize: 11 }} width={56} tickFormatter={axisFormatter} />
              <Tooltip
                formatter={(value, name) => [
                  formatReportValue(toNumber(value), metricColumns.find((column) => column.key === name)?.format),
                  metricColumns.find((column) => column.key === name)?.label ?? name,
                ]}
                contentStyle={{ fontSize: 12, borderRadius: 8 }}
              />
              {barColumns.length > 1 && (
                <Legend wrapperStyle={{ fontSize: 12 }} iconType="circle" iconSize={8} />
              )}
              {barColumns.map((column, index) => (
                <Bar
                  key={column.key}
                  dataKey={column.key}
                  name={column.label}
                  fill={PALETTE[index % PALETTE.length]}
                  radius={[4, 4, 0, 0]}
                  isAnimationActive={false}
                />
              ))}
            </BarChart>
          </ResponsiveContainer>
        </div>
      )}
    </div>
  )
}

const PALETTE = ['#2563eb', '#dc2626', '#16a34a', '#9333ea', '#ea580c', '#0891b2']