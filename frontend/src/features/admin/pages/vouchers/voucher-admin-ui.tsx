/* eslint-disable react-refresh/only-export-components */
import { useEffect, useId, useRef, useState, type ReactNode } from 'react'
import { MoreHorizontal } from 'lucide-react'
import { Badge, type BadgeProps } from '@/features/shared/ui/Badge.tsx'
import { Skeleton } from '@/features/shared/ui/Skeleton.tsx'
import { cn } from '@/lib/utils.ts'
import type { VoucherResponse, VoucherStatus, VoucherType } from '@/types/voucher.ts'
import { VOUCHER_STATUS_META, VOUCHER_TYPE_META } from './voucher-admin-utils.ts'

// Re-export utils so existing consumers importing from this file don't break.
export {
  voucherStatusMeta,
  voucherTypeMeta,
  scopeTypeLabel,
  voucherValueLabel,
  toLocalInput,
  fromLocalInput,
} from './voucher-admin-utils.ts'

type Variant = NonNullable<BadgeProps['variant']>

const STATUS_META: Record<VoucherStatus, { label: string; variant: Variant; dot: string }> = {
  ACTIVE: { ...VOUCHER_STATUS_META.ACTIVE, variant: 'success' },
  SCHEDULED: { ...VOUCHER_STATUS_META.SCHEDULED, variant: 'info' },
  PAUSED: { ...VOUCHER_STATUS_META.PAUSED, variant: 'warning' },
  EXPIRED: { ...VOUCHER_STATUS_META.EXPIRED, variant: 'secondary' },
  EXHAUSTED: { ...VOUCHER_STATUS_META.EXHAUSTED, variant: 'destructive' },
}

const TYPE_META = VOUCHER_TYPE_META

export function VoucherStatusBadge({ status, className }: { status: VoucherStatus; className?: string }) {
  const meta = STATUS_META[status] ?? STATUS_META.PAUSED
  return (
    <Badge variant={meta.variant} className={className}>
      <span className={cn('h-1.5 w-1.5 rounded-full', meta.dot)} aria-hidden="true" />
      {meta.label}
    </Badge>
  )
}

export function VoucherTypeBadge({ type }: { type: VoucherType }) {
  const meta = TYPE_META[type] ?? TYPE_META.PERCENT
  return (
    <span
      className={cn(
        'inline-flex items-center gap-1 rounded-md border px-2 py-0.5 text-[11px] font-bold',
        meta.className,
      )}
    >
      {meta.short}
    </span>
  )
}

/** Thanh tiến độ dùng/ngân sách — chuyển màu theo mức độ. */
export function VoucherProgress({
  value,
  max,
  label,
  caption,
}: {
  value: number
  max: number
  label: ReactNode
  caption?: ReactNode
}) {
  const percent = max > 0 ? Math.min(100, Math.round((value / max) * 100)) : 0
  const tone = percent >= 100 ? 'bg-rose-500' : percent >= 75 ? 'bg-amber-500' : 'bg-emerald-500'

  return (
    <div className="space-y-1">
      <div className="flex items-center justify-between gap-2 text-xs">
        <span className={cn('tabular-nums font-bold', percent >= 100 && 'text-rose-600')}>{label}</span>
        {caption && <span className="text-[11px] text-muted-foreground">{caption}</span>}
      </div>
      <div className="h-1.5 w-full overflow-hidden rounded-full bg-muted">
        <div style={{ width: `${percent}%` }} className={cn('h-full rounded-full transition-all duration-300', tone)} />
      </div>
    </div>
  )
}

/** Badge cờ chiến dịch: nhận ví, cộng dồn, độc quyền, đơn đầu. */
export function VoucherFlagBadges({ voucher, className }: { voucher: VoucherResponse; className?: string }) {
  const flags: { key: string; label: string; variant: Variant }[] = []

  if (voucher.firstOrderOnly) flags.push({ key: 'first', label: 'Đơn đầu', variant: 'purple' })
  if (voucher.claimable) flags.push({ key: 'claim', label: 'Nhận ví', variant: 'info' })
  if (voucher.stackable) flags.push({ key: 'stack', label: 'Cộng dồn', variant: 'outline' })
  if (voucher.exclusive) flags.push({ key: 'excl', label: 'Độc quyền', variant: 'destructive' })
  if (voucher.priority > 0) flags.push({ key: 'prio', label: `Ưu tiên ${voucher.priority}`, variant: 'secondary' })

  if (flags.length === 0) return null

  return (
    <div className={cn('flex flex-wrap items-center gap-1', className)}>
      {flags.map((flag) => (
        <Badge key={flag.key} variant={flag.variant}>
          {flag.label}
        </Badge>
      ))}
    </div>
  )
}

/** Ô KPI dùng trong dải tổng quan. */
export function KpiCard({
  label,
  value,
  hint,
  tone = 'default',
  icon,
}: {
  label: string
  value: ReactNode
  hint?: ReactNode
  tone?: 'default' | 'success' | 'warning' | 'danger' | 'info'
  icon?: ReactNode
}) {
  const toneClass = {
    default: 'text-foreground',
    success: 'text-emerald-600 dark:text-emerald-400',
    warning: 'text-amber-600 dark:text-amber-400',
    danger: 'text-rose-600 dark:text-rose-400',
    info: 'text-blue-600 dark:text-blue-400',
  }[tone]

  const borderAccent = {
    default: 'border-border/80',
    success: 'border-emerald-500/25',
    warning: 'border-amber-500/25',
    danger: 'border-rose-500/25',
    info: 'border-blue-500/25',
  }[tone]

  return (
    <div className={cn('rounded-xl border bg-card px-3.5 py-3 shadow-2xs transition-colors', borderAccent)}>
      <div className="flex items-center justify-between gap-2">
        <p className="truncate text-xs font-medium text-muted-foreground">{label}</p>
        {icon && <span className="shrink-0 text-muted-foreground/70">{icon}</span>}
      </div>
      <p className={cn('mt-1.5 text-xl font-bold tabular-nums leading-none tracking-tight', toneClass)}>{value}</p>
      {hint && <p className="mt-1.5 truncate text-[11px] text-muted-foreground">{hint}</p>}
    </div>
  )
}

const SEGMENT_COLOR_MAP: Record<string, { dot: string; label: string }> = {
  emerald: { dot: 'bg-emerald-500', label: 'Xanh ngọc' },
  blue: { dot: 'bg-blue-500', label: 'Xanh dương' },
  purple: { dot: 'bg-purple-500', label: 'Tím' },
  amber: { dot: 'bg-amber-500', label: 'Vàng hổ phách' },
  rose: { dot: 'bg-rose-500', label: 'Đỏ hồng' },
  slate: { dot: 'bg-slate-500', label: 'Xám' },
}

export function SegmentColorDot({ color }: { color: string | null | undefined }) {
  if (!color) return null
  const meta = SEGMENT_COLOR_MAP[color] ?? { dot: 'bg-slate-400', label: color }
  return (
    <span
      className="inline-flex items-center gap-1.5 rounded-full border border-border/70 bg-muted/40 px-2 py-0.5 text-[11px] font-medium text-muted-foreground"
      title={`Màu nhận diện: ${meta.label}`}
    >
      <span className={cn('h-2 w-2 rounded-full', meta.dot)} aria-hidden="true" />
      <span>{meta.label}</span>
    </span>
  )
}

/** Skeleton mô phỏng đúng cấu trúc bảng mã giảm giá để tránh giật bố cục khi tải. */
export function VoucherTableSkeleton({ rows = 6 }: { rows?: number }) {
  return (
    <div className="overflow-hidden rounded-2xl border bg-card shadow-2xs" aria-busy="true" aria-label="Đang tải danh sách mã giảm giá">
      <div className="hidden md:block">
        <div className="flex items-center gap-4 border-b bg-muted/40 px-4 py-3">
          <Skeleton className="h-4 w-4 rounded" />
          <Skeleton className="h-4 w-24" />
          <Skeleton className="h-4 w-32" />
          <Skeleton className="h-4 w-28" />
          <Skeleton className="h-4 w-24" />
          <Skeleton className="h-4 w-28" />
          <Skeleton className="h-4 w-20" />
          <Skeleton className="ml-auto h-4 w-16" />
        </div>
        <div className="divide-y">
          {Array.from({ length: rows }).map((_, index) => (
            <div key={index} className="flex items-center gap-4 px-4 py-3.5">
              <Skeleton className="h-4 w-4 rounded" />
              <div className="w-28 space-y-1.5">
                <Skeleton className="h-6 w-24 rounded-lg" />
                <Skeleton className="h-3.5 w-16 rounded-full" />
              </div>
              <div className="w-36 space-y-1.5">
                <Skeleton className="h-5 w-28" />
                <Skeleton className="h-3 w-24" />
              </div>
              <div className="w-28 space-y-1.5">
                <Skeleton className="h-3.5 w-24" />
                <Skeleton className="h-3 w-20" />
              </div>
              <div className="w-28 space-y-1.5">
                <Skeleton className="h-2 w-full rounded-full" />
                <Skeleton className="h-3 w-16" />
              </div>
              <div className="w-32 space-y-1.5">
                <Skeleton className="h-2 w-full rounded-full" />
              </div>
              <Skeleton className="h-5 w-20 rounded-full" />
              <div className="ml-auto flex gap-1">
                <Skeleton className="h-8 w-8 rounded-lg" />
                <Skeleton className="h-8 w-8 rounded-lg" />
                <Skeleton className="h-8 w-8 rounded-lg" />
              </div>
            </div>
          ))}
        </div>
      </div>
      <div className="divide-y md:hidden">
        {Array.from({ length: 4 }).map((_, index) => (
          <div key={index} className="space-y-2.5 p-4">
            <div className="flex items-center justify-between">
              <Skeleton className="h-6 w-28 rounded-lg" />
              <Skeleton className="h-5 w-20 rounded-full" />
            </div>
            <Skeleton className="h-4 w-40" />
            <Skeleton className="h-2 w-full rounded-full" />
          </div>
        ))}
      </div>
    </div>
  )
}

export interface OverflowMenuItem {
  key: string
  label: string
  icon?: ReactNode
  onClick: () => void
  disabled?: boolean
  disabledReason?: string
  destructive?: boolean
}

/** Menu thao tác phụ gọn gàng, hỗ trợ phím Esc và bấm ra ngoài để đóng. */
export function RowOverflowMenu({
  label,
  items,
}: {
  label: string
  items: OverflowMenuItem[]
}) {
  const [open, setOpen] = useState(false)
  const containerRef = useRef<HTMLDivElement>(null)
  const menuId = useId()

  useEffect(() => {
    if (!open) return
    const onPointerDown = (event: MouseEvent) => {
      if (!containerRef.current?.contains(event.target as Node)) setOpen(false)
    }
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setOpen(false)
    }
    document.addEventListener('mousedown', onPointerDown)
    document.addEventListener('keydown', onKeyDown)
    return () => {
      document.removeEventListener('mousedown', onPointerDown)
      document.removeEventListener('keydown', onKeyDown)
    }
  }, [open])

  return (
    <div ref={containerRef} className="relative inline-flex">
      <button
        type="button"
        aria-label={label}
        aria-haspopup="menu"
        aria-expanded={open}
        aria-controls={open ? menuId : undefined}
        onClick={() => setOpen((current) => !current)}
        className={cn(
          'inline-flex h-8 w-8 cursor-pointer items-center justify-center rounded-lg text-muted-foreground transition-colors hover:bg-muted hover:text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring',
          open && 'bg-muted text-foreground',
        )}
      >
        <MoreHorizontal className="h-4 w-4" />
      </button>

      {open && (
        <div
          id={menuId}
          role="menu"
          className="absolute right-0 top-full z-30 mt-1 min-w-[180px] rounded-xl border bg-popover p-1 text-popover-foreground shadow-lg"
        >
          {items.map((item) => (
            <button
              key={item.key}
              type="button"
              role="menuitem"
              disabled={item.disabled}
              title={item.disabled ? item.disabledReason : undefined}
              onClick={() => {
                setOpen(false)
                item.onClick()
              }}
              className={cn(
                'flex w-full cursor-pointer items-center gap-2 rounded-lg px-2.5 py-1.5 text-left text-xs font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring',
                item.disabled && 'cursor-not-allowed opacity-45',
                item.destructive
                  ? 'text-destructive hover:bg-destructive/10'
                  : 'text-foreground hover:bg-muted',
              )}
            >
              {item.icon && <span className="shrink-0">{item.icon}</span>}
              <span className="truncate">{item.label}</span>
            </button>
          ))}
        </div>
      )}
    </div>
  )
}