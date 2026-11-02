import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { formatCurrency, formatDate, formatDateTime, formatNumber } from '@/lib/format.ts'
import { vouchersApi } from '@/api/vouchers.ts'
import { Dialog } from '@/features/shared/ui/Dialog.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { Pagination } from '@/features/shared/ui/Pagination.tsx'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/features/shared/ui/Table.tsx'
import { TableSkeleton } from '@/features/shared/ui/Skeleton.tsx'
import { Select } from '@/features/shared/ui/Select.tsx'
import { cn } from '@/lib/utils.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import type { VoucherResponse, VoucherStats, VoucherUsagePoint } from '@/types/voucher.ts'
import { KpiCard, voucherValueLabel } from './voucher-admin-ui.tsx'

const DAY_OPTIONS = [7, 30, 90] as const

/**
 * Hiệu quả chiến dịch: số liệu tổng, biểu đồ dùng theo ngày và lịch sử từng lượt.
 * Biểu đồ vẽ bằng CSS (không thêm thư viện chart) vì chỉ cần một thanh cột đơn giản.
 */
export function VoucherStatsDialog({
  voucher,
  onClose,
}: {
  voucher: VoucherResponse
  onClose: () => void
}) {
  const [days, setDays] = useState<number>(30)
  const [page, setPage] = useState(1)

  const stats = useQuery({
    queryKey: queryKeys.adminVoucherStats(voucher.id),
    queryFn: () => vouchersApi.stats(voucher.id),
  })

  const series = useQuery({
    queryKey: queryKeys.adminVoucherSeries(voucher.id, days),
    queryFn: () => vouchersApi.series(voucher.id, days),
  })

  const usages = useQuery({
    queryKey: queryKeys.adminVoucherUsages(voucher.id, page),
    queryFn: () => vouchersApi.usages(voucher.id, page, 10),
  })

  return (
    <Dialog
      open
      onClose={onClose}
      title={`Hiệu quả mã ${voucher.code}`}
      description={voucherValueLabel(voucher)}
      className="max-w-3xl"
    >
      <div className="space-y-4">
        {stats.isLoading ? (
          <TableSkeleton />
        ) : stats.isError ? (
          <ErrorState error={stats.error} onRetry={() => stats.refetch()} />
        ) : stats.data ? (
          <StatsGrid stats={stats.data} startsAt={voucher.startsAt} expiresAt={voucher.expiresAt} />
        ) : null}

        {/* --------------- Biểu đồ theo ngày --------------- */}
        <section className="space-y-2">
          <div className="flex items-center justify-between gap-2">
            <h3 className="text-sm font-semibold">Lượt dùng theo ngày</h3>
            <Select
              value={String(days)}
              aria-label="Khoảng thời gian"
              onChange={(event) => setDays(Number(event.target.value))}
              className="h-8 w-28 rounded-lg text-xs"
            >
              {DAY_OPTIONS.map((option) => (
                <option key={option} value={option}>
                  {option} ngày
                </option>
              ))}
            </Select>
          </div>
          <UsageBars points={series.data ?? []} isLoading={series.isLoading} />
        </section>

        {/* --------------- Lịch sử dùng --------------- */}
        <section className="space-y-2">
          <h3 className="text-sm font-semibold">Lịch sử dùng mã</h3>
          {usages.isLoading ? (
            <TableSkeleton />
          ) : usages.isError ? (
            <ErrorState error={usages.error} onRetry={() => usages.refetch()} />
          ) : !usages.data || usages.data.items.length === 0 ? (
            <p className="rounded-lg border border-dashed py-6 text-center text-xs text-muted-foreground">
              Chưa có lượt dùng nào.
            </p>
          ) : (
            <>
              <div className="overflow-hidden rounded-xl border">
                <Table>
                  <TableHeader className="bg-muted/40">
                    <TableRow>
                      <TableHead className="text-xs">Mã đơn</TableHead>
                      <TableHead className="text-xs">Khách</TableHead>
                      <TableHead className="text-xs">Chiết khấu</TableHead>
                      <TableHead className="text-xs">Thời gian</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {usages.data.items.map((usage) => (
                      <TableRow key={usage.id} className="text-xs">
                        <TableCell className="font-mono font-semibold">
                          {usage.orderId ? `#${usage.orderId.slice(0, 8)}` : '—'}
                        </TableCell>
                        <TableCell className="font-mono text-muted-foreground">
                          {usage.userId.slice(0, 8)}
                        </TableCell>
                        <TableCell className="font-semibold text-emerald-600">
                          {formatCurrency(usage.discountAmount)}
                        </TableCell>
                        <TableCell className="text-muted-foreground">
                          {formatDateTime(usage.createdAt)}
                        </TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              </div>
              <Pagination
                page={usages.data.page}
                totalPages={usages.data.totalPages}
                totalElements={usages.data.totalElements}
                onPageChange={setPage}
              />
            </>
          )}
        </section>
      </div>
    </Dialog>
  )
}

function StatsGrid({ stats, startsAt, expiresAt }: { stats: VoucherStats; startsAt: string; expiresAt: string }) {
  const lowBudget =
    stats.budgetRemaining != null &&
    (stats.budgetRemaining <= 0 || (stats.budgetBurnRate ?? 0) >= 85)

  return (
    <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-3">
      <KpiCard label="Lượt dùng" value={formatNumber(stats.usedCount)} />
      <KpiCard label="Khách dùng" value={formatNumber(stats.distinctUsers)} />
      <KpiCard label="Lượt nhận ví" value={formatNumber(stats.claimCount)} />
      <KpiCard label="Đơn có dùng" value={formatNumber(stats.orderCount)} />
      <KpiCard label="Tổng chiết khấu" value={formatCurrency(stats.totalDiscount)} />
      <KpiCard label="Bình quân mỗi lượt" value={formatCurrency(stats.avgDiscountPerUse)} />
      <KpiCard
        label="Trung bình/ngày"
        value={formatNumber(stats.avgUsesPerDay)}
        hint={`Trong ${formatDate(startsAt)} → ${formatDate(expiresAt)}`}
      />
      <KpiCard
        label="Ngân sách còn lại"
        value={stats.budgetRemaining == null ? 'Không giới hạn' : formatCurrency(stats.budgetRemaining)}
        hint={
          stats.budgetAmount == null
            ? 'Mã không đặt trước ngân sách'
            : `Đã dùng ${stats.budgetBurnRate ?? 0}% ngân sách`
        }
        tone={stats.budgetAmount == null ? 'default' : lowBudget ? 'warning' : 'success'}
      />
    </div>
  )
}

function UsageBars({ points, isLoading }: { points: VoucherUsagePoint[]; isLoading: boolean }) {
  if (isLoading) {
    return (
      <div className="flex h-28 items-end gap-1 rounded-xl border p-3">
        {Array.from({ length: 14 }).map((_, index) => (
          <div
            key={index}
            className="h-full w-full animate-pulse rounded bg-muted"
            style={{ opacity: 1 - index * 0.05 }}
          />
        ))}
      </div>
    )
  }

  if (points.length === 0) {
    return (
      <p className="rounded-lg border border-dashed py-6 text-center text-xs text-muted-foreground">
        Chưa có dữ liệu trong khoảng thời gian này.
      </p>
    )
  }

  const peak = Math.max(...points.map((point) => point.uses), 1)

  return (
    <div className="rounded-xl border p-3">
      <div className="flex h-28 items-end gap-1">
        {points.map((point) => (
          <div key={point.date} className="group relative flex-1" title={`${formatDate(point.date)}: ${point.uses} lượt · ${formatCurrency(point.discount)}`}>
            <div
              className={cn(
                'w-full rounded-t bg-primary/70 transition-colors group-hover:bg-primary',
                point.uses === 0 && 'h-1 bg-muted',
              )}
              style={{ height: point.uses === 0 ? undefined : `${Math.max(6, (point.uses / peak) * 100)}%` }}
            />
          </div>
        ))}
      </div>
      <div className="mt-2 flex justify-between text-[10px] text-muted-foreground">
        <span>{formatDate(points[0].date)}</span>
        <span>Đỉnh {formatNumber(peak)} lượt/ngày</span>
        <span>{formatDate(points[points.length - 1].date)}</span>
      </div>
    </div>
  )
}