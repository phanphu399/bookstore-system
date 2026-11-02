/* eslint-disable react-refresh/only-export-components */
import type { ReactNode } from 'react'
import { Badge, type BadgeProps } from '@/features/shared/ui/Badge.tsx'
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
}: {
  label: string
  value: ReactNode
  hint?: ReactNode
  tone?: 'default' | 'success' | 'warning' | 'danger'
}) {
  const toneClass = {
    default: 'text-foreground',
    success: 'text-emerald-600',
    warning: 'text-amber-600',
    danger: 'text-rose-600',
  }[tone]

  return (
    <div className="rounded-xl border bg-card px-3.5 py-3 shadow-2xs">
      <p className="truncate text-[11px] font-medium uppercase tracking-wide text-muted-foreground">{label}</p>
      <p className={cn('mt-1 text-xl font-bold tabular-nums leading-none', toneClass)}>{value}</p>
      {hint && <p className="mt-1 truncate text-[11px] text-muted-foreground">{hint}</p>}
    </div>
  )
}