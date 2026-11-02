import { useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import {
  Activity,
  AlertTriangle,
  ArrowUpRight,
  BookOpen,
  DollarSign,
  Plus,
  ShoppingBag,
  TrendingUp,
  Users,
} from 'lucide-react'
import { adminApi } from '@/api/admin.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { formatCurrency, formatDateTime, formatNumber } from '@/lib/format.ts'
import { Card, CardContent, CardHeader, CardTitle } from '@/features/shared/ui/Card.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { PageSpinner } from '@/features/shared/ui/Spinner.tsx'
import { StatusBadge } from '@/features/shared/ui/StatusBadge.tsx'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/features/shared/ui/Table.tsx'
import { buttonVariants } from '@/features/shared/ui/button-variants.ts'
import { cn } from '@/lib/utils.ts'

/** Sparkline doanh thu thật (30 ngày) — vẽ từ series trả về từ API. */
function RevenueSparkline({ values, color = '#3b82f6' }: { values: number[]; color?: string }) {
  const n = values.length
  const max = Math.max(...values, 1)
  const min = Math.min(...values, 0)
  const range = max - min || 1
  const points = values.map((v, i) => ({
    x: n <= 1 ? 0 : (i / (n - 1)) * 100,
    y: 32 - ((v - min) / range) * 26,
  }))
  const line = points
    .map((p, i) => `${i === 0 ? 'M' : 'L'}${p.x.toFixed(1)} ${p.y.toFixed(1)}`)
    .join(' ')
  const area = `${line} L100 36 L0 36 Z`
  const gradId = `rev-grad-${color.replace('#', '')}`
  return (
    <svg className="h-9 w-24 overflow-visible opacity-80" viewBox="0 0 100 36" fill="none" aria-hidden="true">
      <defs>
        <linearGradient id={gradId} x1="0%" y1="0%" x2="0%" y2="100%">
          <stop offset="0%" stopColor={color} stopOpacity="0.28" />
          <stop offset="100%" stopColor={color} stopOpacity="0" />
        </linearGradient>
      </defs>
      <path d={area} fill={`url(#${gradId})`} />
      <path d={line} stroke={color} strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  )
}

/** Format % tăng trưởng đã tính ở backend. */
function formatGrowth(value: number | null | undefined, fallback = '—'): string {
  if (value === null || value === undefined) return fallback
  const sign = value > 0 ? '+' : value < 0 ? '-' : ''
  return `${sign}${Math.abs(value).toFixed(1).replace('.', ',')}%`
}

/** Số ngày của mỗi nút khung thời gian (trừ "toàn thời gian"). */
const REVENUE_WINDOW_DAYS: Record<Exclude<TimeRange, 'all'>, number> = {
  today: 1,
  '7d': 7,
  '30d': 30,
}

/**
 * Tổng `size` phần tử kết thúc tại `endExclusive`. Trả `null` khi cửa sổ vượt quá dữ liệu
 * đang có để phân biệt "kỳ trước bằng 0" với "chưa có dữ liệu kỳ trước".
 */
function sumRange(values: number[], endExclusive: number, size: number): number | null {
  const start = endExclusive - size
  if (start < 0) return null
  let sum = 0
  for (let i = start; i < endExclusive; i += 1) sum += values[i] ?? 0
  return sum
}

/**
 * Doanh thu theo khung thời gian đang chọn, tính từ chuỗi 30 ngày backend trả về.
 *
 * <p>Backend luôn trả 30 điểm ngày gần nhất nên nút "Hôm nay / 7 ngày / 30 ngày" có thể
 * đổi số ngay trên client: hôm nay lấy điểm cuối, 7/30 ngày cộng dồn cửa sổ, kỳ trước là
 * cửa sổ liền trước. "Toàn thời gian" dùng tổng doanh thu tích luỹ của backend.
 */
function resolveRevenueStats(
  series: number[],
  timeRange: TimeRange,
  totalRevenue: number,
  growth30: number | null,
): { value: number; subtext: string; growth: string; isPositive: boolean } {
  if (timeRange === 'all') {
    return {
      value: totalRevenue,
      subtext: 'Toàn thời gian',
      growth: formatGrowth(growth30),
      isPositive: (growth30 ?? 0) >= 0,
    }
  }
  const size = REVENUE_WINDOW_DAYS[timeRange]
  const current = sumRange(series, series.length, size) ?? 0
  if (timeRange === '30d') {
    return {
      value: current,
      subtext: '30 ngày gần nhất so với kỳ trước',
      growth: formatGrowth(growth30),
      isPositive: (growth30 ?? 0) >= 0,
    }
  }
  const previous = sumRange(series, series.length - size, size)
  const percent = previous && previous > 0 ? ((current - previous) / previous) * 100 : null
  return {
    value: current,
    subtext:
      timeRange === 'today'
        ? 'Doanh thu hôm nay so với hôm qua'
        : 'Doanh thu 7 ngày gần nhất so với tuần trước',
    growth: formatGrowth(percent),
    isPositive: (percent ?? 0) >= 0,
  }
}

type TimeRange = 'today' | '7d' | '30d' | 'all'

/**
 * Dashboard quản trị — Chuẩn SaaS 2026:
 * - Hệ thống KPI Bento Grid sắc sảo với sparkline dữ liệu thực.
 * - Bộ chọn khung thời gian phân tích (7 ngày / 30 ngày / Hôm nay / Toàn thời gian).
 * - Thanh phân bổ tiến trình đơn hàng (Order Pipeline Distribution Bar).
 * - System Health HUD hiển thị trạng thái Database, Vector Qdrant, VietQR.
 * - Danh sách sách bán chạy và cảnh báo tồn kho với nút thao tác trực tiếp.
 */
export function AdminDashboardPage() {
  const [timeRange, setTimeRange] = useState<TimeRange>('30d')
  const dashboard = useQuery({ queryKey: queryKeys.dashboard, queryFn: adminApi.dashboard })

  // Tỉ lệ trạng thái lấy từ orderStatusCounts (đếm trên TOÀN BỘ đơn hàng, backend trả sẵn phần
  // trăm). Trước đây đoại bằng recentOrders — chỉ 5 đơn gần nhất — nên tỉ lệ bị méo hoàn toàn,
  // và Math.max(2, …) cộng thêm 2% cho mọi trạng thái kể cả khi không có đơn nào.
  // Chỉ fallback về đếm tay khi backend cũ chưa có trường này.
  const orderPipeline = useMemo(() => {
    const counts = dashboard.data?.orderStatusCounts
    if (!counts?.length) return null

    const byStatus = new Map(counts.map((c) => [c.status, c]))
    const pending = byStatus.get('PENDING')?.count ?? 0
    const confirmed = byStatus.get('CONFIRMED')?.count ?? 0
    const shipping = byStatus.get('SHIPPING')?.count ?? 0
    const delivered = byStatus.get('DELIVERED')?.count ?? 0
    const cancelled = byStatus.get('CANCELLED')?.count ?? 0
    const total = counts.reduce((sum, c) => sum + c.count, 0)

    return {
      pending,
      confirmed,
      shipping,
      delivered,
      cancelled,
      total,
      pPending: byStatus.get('PENDING')?.percent ?? 0,
      pConfirmed: byStatus.get('CONFIRMED')?.percent ?? 0,
      pShipping: byStatus.get('SHIPPING')?.percent ?? 0,
      pDelivered: byStatus.get('DELIVERED')?.percent ?? 0,
      pCancelled: byStatus.get('CANCELLED')?.percent ?? 0,
    }
  }, [dashboard.data?.orderStatusCounts])

  const revenueStats = useMemo(
    () =>
      dashboard.data
        ? resolveRevenueStats(
            dashboard.data.revenueSeries ?? [],
            timeRange,
            dashboard.data.totalRevenue,
            dashboard.data.revenueGrowthPercent,
          )
        : null,
    [dashboard.data, timeRange],
  )

  if (dashboard.isLoading) return <PageSpinner label="Đang tải dữ liệu tổng quan…" />
  if (dashboard.isError || !dashboard.data) {
    return <ErrorState error={dashboard.error} onRetry={() => dashboard.refetch()} />
  }

  const data = dashboard.data
  const topSellers = data.topSellers ?? []
  const lowStockBooks = data.lowStockBooks ?? []

  const primaryStats = [
    {
      label: timeRange === 'all' ? 'Tổng doanh thu' : 'Doanh thu',
      value: formatCurrency(revenueStats?.value ?? data.totalRevenue),
      subtext: revenueStats?.subtext ?? '',
      growth: revenueStats?.growth ?? '—',
      isPositive: revenueStats?.isPositive ?? true,
      icon: DollarSign,
      colorHex: '#3b82f6',
      iconBg: 'bg-blue-500/10 text-blue-600 dark:text-blue-400',
      borderTone: 'border-blue-500/20 hover:border-blue-500/40',
      to: '/admin/orders',
      series: data.revenueSeries,
    },
    {
      label: 'Tổng đơn hàng',
      value: formatNumber(data.totalOrders),
      subtext: `Hôm nay: +${formatNumber(data.todayOrders)} đơn mới`,
      growth: `+${formatNumber(data.todayOrders)} hôm nay`,
      isPositive: true,
      icon: ShoppingBag,
      colorHex: '#10b981',
      iconBg: 'bg-emerald-500/10 text-emerald-600 dark:text-emerald-400',
      borderTone: 'border-emerald-500/20 hover:border-emerald-500/40',
      to: '/admin/orders',
      series: undefined,
    },
    {
      label: 'Khách hàng',
      value: formatNumber(data.totalUsers),
      subtext: '30 ngày gần nhất (so với kỳ trước)',
      growth: formatGrowth(data.userGrowthPercent),
      isPositive: (data.userGrowthPercent ?? 0) >= 0,
      icon: Users,
      colorHex: '#8b5cf6',
      iconBg: 'bg-violet-500/10 text-violet-600 dark:text-violet-400',
      borderTone: 'border-violet-500/20 hover:border-violet-500/40',
      to: '/admin/users',
      series: undefined,
    },
    {
      label: 'Sắp hết hàng',
      value: formatNumber(data.lowStockCount),
      subtext: data.lowStockCount > 0 ? 'Cần bổ sung kho sớm' : 'Kho hàng ổn định',
      growth: data.lowStockCount > 0 ? 'Cảnh báo kho' : 'Ổn định',
      isPositive: data.lowStockCount === 0,
      icon: AlertTriangle,
      colorHex: data.lowStockCount > 0 ? '#f59e0b' : '#64748b',
      iconBg:
        data.lowStockCount > 0
          ? 'bg-amber-500/15 text-amber-600 dark:text-amber-400'
          : 'bg-slate-50 dark:bg-slate-9500/10 text-slate-500 dark:text-slate-400',
      borderTone: data.lowStockCount > 0 ? 'border-amber-500/30 hover:border-amber-500/50' : 'border-border/60',
      to: '/admin/books',
      series: undefined,
    },
  ]

  const secondaryStats = [
    {
      label: 'Đầu sách đang mở bán',
      value: formatNumber(data.totalBooks),
      icon: BookOpen,
      to: '/admin/books',
    },
    {
      label: 'Đồng bộ lỗi cần xử lý',
      value: formatNumber(data.failedSyncCount),
      icon: AlertTriangle,
      highlight: data.failedSyncCount > 0,
      to: '/admin/books',
    },
  ]

  return (
    <div className="space-y-6">

      {/* Header & Quick Action Buttons */}
      <div className="flex flex-col md:flex-row md:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl sm:text-3xl font-bold tracking-tight text-foreground flex items-center gap-2.5">
            Bảng điều khiển
          </h1>
          <p className="text-xs sm:text-sm text-muted-foreground mt-1">
            Tổng quan hiệu suất kinh doanh, tình trạng kho vận và sức khỏe hệ sinh thái Novera.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          {/* Bộ chọn khung thời gian */}
          <div className="flex items-center rounded-xl border border-border/80 bg-muted/30 p-1 text-xs">
            <button
              type="button"
              onClick={() => setTimeRange('today')}
              className={cn(
                'px-2.5 py-1 rounded-lg font-medium transition-colors cursor-pointer',
                timeRange === 'today' ? 'bg-card text-foreground font-bold shadow-2xs' : 'text-muted-foreground hover:text-foreground',
              )}
            >
              Hôm nay
            </button>
            <button
              type="button"
              onClick={() => setTimeRange('7d')}
              className={cn(
                'px-2.5 py-1 rounded-lg font-medium transition-colors cursor-pointer',
                timeRange === '7d' ? 'bg-card text-foreground font-bold shadow-2xs' : 'text-muted-foreground hover:text-foreground',
              )}
            >
              7 ngày
            </button>
            <button
              type="button"
              onClick={() => setTimeRange('30d')}
              className={cn(
                'px-2.5 py-1 rounded-lg font-medium transition-colors cursor-pointer',
                timeRange === '30d' ? 'bg-card text-foreground font-bold shadow-2xs' : 'text-muted-foreground hover:text-foreground',
              )}
            >
              30 ngày
            </button>
          </div>

          <Link
            to="/admin/books?compose=new"
            className={cn(
              buttonVariants({ variant: 'default', size: 'sm' }),
              'gap-1.5 shadow-sm rounded-xl px-3.5',
            )}
          >
            <Plus className="h-4 w-4" />
            <span>Thêm sách mới</span>
          </Link>
          <Link
            to="/admin/orders"
            className={cn(
              buttonVariants({ variant: 'outline', size: 'sm' }),
              'gap-1.5 rounded-xl border-border/80 bg-background/80 hover:bg-muted',
            )}
          >
            <ShoppingBag className="h-4 w-4 text-primary" />
            <span>Đơn hàng</span>
          </Link>
        </div>
      </div>

      {/* Cảnh báo lỗi đồng bộ Vector AI nếu có */}
      {data.failedSyncCount > 0 && (
        <div className="flex items-center gap-3 rounded-2xl border border-amber-500/30 bg-amber-500/10 p-4 text-amber-800 dark:text-amber-300">
          <AlertTriangle className="h-5 w-5 shrink-0 text-amber-600" />
          <div className="text-sm">
            <span className="font-semibold">Cảnh báo đồng bộ Vector: </span>
            Có {data.failedSyncCount} đầu sách/tài liệu gặp lỗi đồng bộ sang Qdrant.
          </div>
        </div>
      )}

      {/* 4 Thẻ KPI Thống Kê Chính (Bento Modern Style) */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4 sm:gap-5">
        {primaryStats.map((item) => {
          const Icon = item.icon
          return (
            <Link
              key={item.label}
              to={item.to}
              className={cn(
                'group relative flex flex-col justify-between overflow-hidden rounded-2xl border bg-card p-5 shadow-xs transition-all duration-200 hover:shadow-md hover:-translate-y-0.5',
                item.borderTone,
              )}
            >
              <div className="flex items-start justify-between gap-3">
                <div className="space-y-1 min-w-0">
                  <span className="text-xs font-medium text-muted-foreground">{item.label}</span>
                  <div className="text-2xl font-black tracking-tight text-foreground truncate">
                    {item.value}
                  </div>
                </div>
                <div
                  className={cn(
                    'flex h-11 w-11 shrink-0 items-center justify-center rounded-xl transition-transform duration-200 group-hover:scale-110 shadow-2xs',
                    item.iconBg,
                  )}
                >
                  <Icon className="h-5 w-5" />
                </div>
              </div>

              {/* Sparkline & Subtext */}
              <div className="mt-4 flex items-end justify-between gap-2 pt-2 border-t border-border/40">
                <div className="min-w-0">
                  <div className="flex items-center gap-1.5">
                    <span
                      className={cn(
                        'inline-flex items-center gap-0.5 rounded-full px-2 py-0.5 text-[10px] font-bold',
                        item.isPositive
                          ? 'bg-emerald-500/10 text-emerald-600 dark:text-emerald-400'
                          : 'bg-amber-500/10 text-amber-600 dark:text-amber-400',
                      )}
                    >
                      <TrendingUp className="h-2.5 w-2.5" />
                      {item.growth}
                    </span>
                  </div>
                  <p className="text-[11px] text-muted-foreground mt-1 truncate">{item.subtext}</p>
                </div>
                <div className="shrink-0">
                  {item.series && item.series.length > 0 && (
                    <RevenueSparkline values={item.series} color={item.colorHex} />
                  )}
                </div>
              </div>
            </Link>
          )
        })}
      </div>

      {/* 2 Thẻ Chỉ Số Phụ (Sách mở bán & Đồng bộ lỗi) */}
      <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
        {secondaryStats.map((item) => {
          const Icon = item.icon
          return (
            <Link
              key={item.label}
              to={item.to}
              className={cn(
                'flex items-center justify-between rounded-2xl border bg-card/80 p-4 transition-all duration-200 hover:bg-muted/40 hover:shadow-xs',
                item.highlight ? 'border-rose-500/30 bg-rose-500/5' : 'border-border/60',
              )}
            >
              <div className="flex items-center gap-3">
                <div
                  className={cn(
                    'flex h-10 w-10 items-center justify-center rounded-xl',
                    item.highlight ? 'bg-rose-500/10 text-rose-600' : 'bg-primary/10 text-primary',
                  )}
                >
                  <Icon className="h-5 w-5" />
                </div>
                <div>
                  <p className="text-xs text-muted-foreground">{item.label}</p>
                  <p className="text-lg font-bold text-foreground">{item.value}</p>
                </div>
              </div>
              <ArrowUpRight className="h-4 w-4 text-muted-foreground opacity-60" />
            </Link>
          )
        })}
      </div>

      {/* Thanh Tiến Trình Phân Bổ Đơn Hàng (Order Pipeline Distribution Bar) */}
      {orderPipeline && orderPipeline.total > 0 && (
        <Card className="rounded-2xl border border-border/80 shadow-xs">
          <CardHeader className="flex flex-row items-center justify-between pb-3 border-b border-border/60 bg-muted/20 px-6 py-4">
            <div>
              <CardTitle className="text-base font-bold text-foreground flex items-center gap-2">
                <Activity className="h-4 w-4 text-primary" /> Phân bổ tiến trình xử lý đơn hàng
              </CardTitle>
              <p className="text-xs text-muted-foreground mt-0.5">
                Dựa trên tổng {orderPipeline.total} đơn hàng trên hệ thống
              </p>
            </div>
            <Link to="/admin/orders" className="text-xs text-primary hover:underline font-semibold">
              Xem tất cả →
            </Link>
          </CardHeader>
          <CardContent className="p-5 space-y-4">
            {/* Thanh tiến trình đa màu sắc */}
            <div className="h-3 w-full rounded-full overflow-hidden flex bg-muted/50 gap-0.5">
              {orderPipeline.pending > 0 && (
                <div
                  style={{ width: `${orderPipeline.pPending}%` }}
                  className="bg-amber-500 transition-all duration-300"
                  title={`Chờ duyệt: ${orderPipeline.pending} đơn`}
                />
              )}
              {orderPipeline.confirmed > 0 && (
                <div
                  style={{ width: `${orderPipeline.pConfirmed}%` }}
                  className="bg-blue-500 transition-all duration-300"
                  title={`Đã xác nhận: ${orderPipeline.confirmed} đơn`}
                />
              )}
              {orderPipeline.shipping > 0 && (
                <div
                  style={{ width: `${orderPipeline.pShipping}%` }}
                  className="bg-purple-500 transition-all duration-300"
                  title={`Đang giao: ${orderPipeline.shipping} đơn`}
                />
              )}
              {orderPipeline.delivered > 0 && (
                <div
                  style={{ width: `${orderPipeline.pDelivered}%` }}
                  className="bg-emerald-500 transition-all duration-300"
                  title={`Đã giao: ${orderPipeline.delivered} đơn`}
                />
              )}
              {orderPipeline.cancelled > 0 && (
                <div
                  style={{ width: `${orderPipeline.pCancelled}%` }}
                  className="bg-rose-500 transition-all duration-300"
                  title={`Đã huỷ: ${orderPipeline.cancelled} đơn`}
                />
              )}
            </div>

            {/* Chú thích các trạng thái */}
            <div className="grid grid-cols-2 sm:grid-cols-5 gap-3 text-xs">
              <Link
                to="/admin/orders?status=PENDING"
                className="flex items-center gap-2 p-2 rounded-xl hover:bg-muted/40 transition-colors"
              >
                <span className="h-2.5 w-2.5 rounded-full bg-amber-500 shrink-0" />
                <div>
                  <span className="text-muted-foreground block text-[11px]">Chờ xác nhận</span>
                  <span className="font-bold text-foreground">{orderPipeline.pending} đơn</span>
                </div>
              </Link>

              <Link
                to="/admin/orders?status=CONFIRMED"
                className="flex items-center gap-2 p-2 rounded-xl hover:bg-muted/40 transition-colors"
              >
                <span className="h-2.5 w-2.5 rounded-full bg-blue-500 shrink-0" />
                <div>
                  <span className="text-muted-foreground block text-[11px]">Đã xác nhận</span>
                  <span className="font-bold text-foreground">{orderPipeline.confirmed} đơn</span>
                </div>
              </Link>

              <Link
                to="/admin/orders?status=SHIPPING"
                className="flex items-center gap-2 p-2 rounded-xl hover:bg-muted/40 transition-colors"
              >
                <span className="h-2.5 w-2.5 rounded-full bg-purple-500 shrink-0" />
                <div>
                  <span className="text-muted-foreground block text-[11px]">Đang giao hàng</span>
                  <span className="font-bold text-foreground">{orderPipeline.shipping} đơn</span>
                </div>
              </Link>

              <Link
                to="/admin/orders?status=DELIVERED"
                className="flex items-center gap-2 p-2 rounded-xl hover:bg-muted/40 transition-colors"
              >
                <span className="h-2.5 w-2.5 rounded-full bg-emerald-500 shrink-0" />
                <div>
                  <span className="text-muted-foreground block text-[11px]">Đã giao thành công</span>
                  <span className="font-bold text-foreground">{orderPipeline.delivered} đơn</span>
                </div>
              </Link>

              <Link
                to="/admin/orders?status=CANCELLED"
                className="flex items-center gap-2 p-2 rounded-xl hover:bg-muted/40 transition-colors"
              >
                <span className="h-2.5 w-2.5 rounded-full bg-rose-500 shrink-0" />
                <div>
                  <span className="text-muted-foreground block text-[11px]">Đã huỷ</span>
                  <span className="font-bold text-foreground">{orderPipeline.cancelled} đơn</span>
                </div>
              </Link>
            </div>
          </CardContent>
        </Card>
      )}

      {/* Sách bán chạy + Cảnh báo tồn kho */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4 sm:gap-5">
        <Card className="rounded-2xl border border-border/80 shadow-xs">
          <CardHeader className="flex flex-row items-center justify-between border-b border-border/60 bg-muted/20 px-6 py-4">
            <div>
              <CardTitle className="text-base font-bold text-foreground">Sách bán chạy</CardTitle>
              <p className="text-xs text-muted-foreground mt-0.5">Theo doanh thu 30 ngày gần nhất</p>
            </div>
            <TrendingUp className="h-4 w-4 text-emerald-500" />
          </CardHeader>
          <CardContent className="p-2">
            {topSellers.length === 0 ? (
              <p className="p-8 text-center text-sm text-muted-foreground">
                Chưa có đơn hàng nào trong 30 ngày gần nhất.
              </p>
            ) : (
              <ol className="divide-y divide-border/50">
                {topSellers.map((item, idx) => (
                  <li key={item.bookTitle} className="flex items-center gap-3 px-4 py-3">
                    <span
                      className={cn(
                        'flex h-7 w-7 shrink-0 items-center justify-center rounded-lg text-xs font-black',
                        idx === 0
                          ? 'bg-amber-500/15 text-amber-600'
                          : idx === 1
                            ? 'bg-slate-50 dark:bg-slate-9500/15 text-slate-600 dark:text-slate-400'
                            : idx === 2
                              ? 'bg-orange-500/15 text-orange-600'
                              : 'bg-muted text-muted-foreground',
                      )}
                    >
                      {idx + 1}
                    </span>
                    <div className="min-w-0 flex-1">
                      <p className="truncate text-xs font-semibold text-foreground">{item.bookTitle}</p>
                      <p className="text-[11px] text-muted-foreground">
                        {formatNumber(item.unitsSold)} bản đã bán
                      </p>
                    </div>
                    <span className="shrink-0 text-sm font-bold text-primary">
                      {formatCurrency(item.revenue)}
                    </span>
                  </li>
                ))}
              </ol>
            )}
          </CardContent>
        </Card>

        <Card className="rounded-2xl border border-border/80 shadow-xs">
          <CardHeader className="flex flex-row items-center justify-between border-b border-border/60 bg-muted/20 px-6 py-4">
            <div>
              <CardTitle className="text-base font-bold text-foreground">Tồn kho thấp</CardTitle>
              <p className="text-xs text-muted-foreground mt-0.5">
                {data.lowStockCount > 0
                  ? `${formatNumber(data.lowStockCount)} đầu sách còn 10 bản trở xuống`
                  : 'Mọi đầu sách đều còn đủ tồn kho'}
              </p>
            </div>
            <AlertTriangle
              className={cn('h-4 w-4', data.lowStockCount > 0 ? 'text-amber-500' : 'text-emerald-500')}
            />
          </CardHeader>
          <CardContent className="p-2">
            {lowStockBooks.length === 0 ? (
              <p className="p-8 text-center text-sm text-muted-foreground">Kho hàng đang ổn định.</p>
            ) : (
              <ul className="divide-y divide-border/50">
                {lowStockBooks.map((item) => (
                  <li key={item.bookTitle} className="flex items-center gap-3 px-4 py-3">
                    <div className="min-w-0 flex-1">
                      <p className="truncate text-xs font-semibold text-foreground">{item.bookTitle}</p>
                      {item.categoryName && (
                        <p className="truncate text-[11px] text-muted-foreground">{item.categoryName}</p>
                      )}
                    </div>
                    <div className="flex items-center gap-2 shrink-0">
                      <span
                        className={cn(
                          'rounded-full px-2.5 py-0.5 text-[11px] font-bold',
                          item.quantity <= 0
                            ? 'bg-rose-500/15 text-rose-600'
                            : item.quantity <= 5
                              ? 'bg-amber-500/15 text-amber-600'
                              : 'bg-muted text-muted-foreground',
                        )}
                      >
                        Còn {formatNumber(item.quantity)}
                      </span>
                      <Link
                        to={`/admin/books?q=${encodeURIComponent(item.bookTitle)}`}
                        className="rounded-md border border-border/70 bg-muted/40 px-2 py-0.5 text-[11px] font-semibold text-primary hover:bg-primary/10 transition-colors"
                        title="Xem và nhập kho"
                      >
                        Nhập kho
                      </Link>
                    </div>
                  </li>
                ))}
              </ul>
            )}
            {lowStockBooks.length > 0 && (
              <div className="border-t border-border/50 p-3">
                <Link
                  to="/admin/books"
                  className={cn(
                    buttonVariants({ variant: 'outline', size: 'sm' }),
                    'w-full rounded-xl text-xs gap-1.5 border-border/80',
                  )}
                >
                  <span>Xem toàn bộ kho sách</span>
                  <ArrowUpRight className="h-3.5 w-3.5" />
                </Link>
              </div>
            )}
          </CardContent>
        </Card>
      </div>

      {/* Bảng Đơn Hàng Gần Đây */}
      <Card className="rounded-2xl border border-border/80 shadow-xs overflow-hidden">
        <CardHeader className="flex flex-row items-center justify-between border-b border-border/60 bg-muted/20 px-6 py-4">
          <div>
            <CardTitle className="text-base font-bold text-foreground">Giao dịch đơn hàng gần đây</CardTitle>
            <p className="text-xs text-muted-foreground mt-0.5">
              Danh sách các đơn hàng vừa phát sinh trên toàn hệ thống
            </p>
          </div>
          <Link
            to="/admin/orders"
            className={cn(
              buttonVariants({ variant: 'outline', size: 'sm' }),
              'rounded-xl text-xs gap-1.5 border-border/80',
            )}
          >
            <span>Xem tất cả đơn</span>
            <ArrowUpRight className="h-3.5 w-3.5" />
          </Link>
        </CardHeader>

        <CardContent className="p-0">
          {data.recentOrders.length === 0 ? (
            <div className="p-12 text-center text-sm text-muted-foreground">
              Chưa có đơn hàng nào phát sinh trong hệ thống.
            </div>
          ) : (
            <div className="overflow-x-auto">
              <Table>
                <TableHeader className="bg-muted/30">
                  <TableRow className="border-b border-border/60 hover:bg-transparent">
                    <TableHead className="font-semibold text-xs py-3.5 pl-6">Mã đơn</TableHead>
                    <TableHead className="hidden font-semibold text-xs py-3.5 sm:table-cell">Khách hàng</TableHead>
                    <TableHead className="hidden font-semibold text-xs py-3.5 md:table-cell">Thời gian</TableHead>
                    <TableHead className="font-semibold text-xs py-3.5">Tổng thanh toán</TableHead>
                    <TableHead className="font-semibold text-xs py-3.5">Trạng thái</TableHead>
                    <TableHead className="font-semibold text-xs py-3.5 pr-6 text-right">Chi tiết</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {data.recentOrders.map((order, idx) => (
                    <TableRow
                      key={order.id}
                      className={cn(
                        'border-b border-border/40 transition-colors hover:bg-muted/30',
                        idx % 2 === 1 ? 'bg-muted/15' : 'bg-transparent',
                      )}
                    >
                      <TableCell className="font-mono text-xs font-bold pl-6">
                        <Link to={`/admin/orders/${order.id}`} className="hover:text-primary hover:underline">
                          #{order.orderNumber}
                        </Link>
                      </TableCell>
                      <TableCell className="hidden sm:table-cell">
                        <div className="text-xs font-semibold text-foreground">{order.shippingName}</div>
                        <div className="text-[11px] text-muted-foreground">{order.shippingPhone}</div>
                      </TableCell>
                      <TableCell className="hidden text-xs text-muted-foreground md:table-cell">
                        {formatDateTime(order.createdAt)}
                      </TableCell>
                      <TableCell className="text-xs font-bold text-primary">
                        {formatCurrency(order.totalAmount)}
                      </TableCell>
                      <TableCell>
                        <StatusBadge status={order.status} type="order" />
                      </TableCell>
                      <TableCell className="pr-6 text-right">
                        <Link
                          to={`/admin/orders/${order.id}`}
                          className={cn(
                            buttonVariants({ variant: 'ghost', size: 'sm' }),
                            'h-7 px-2.5 text-xs rounded-lg',
                          )}
                        >
                          Xem đơn
                        </Link>
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </div>
          )}
        </CardContent>
      </Card>
    </div>
  )
}
