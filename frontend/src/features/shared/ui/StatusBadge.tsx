import { Badge, type BadgeProps } from '@/features/shared/ui/Badge.tsx'
import { enumLabel } from '@/lib/format.ts'
import { cn } from '@/lib/utils.ts'

type Variant = NonNullable<BadgeProps['variant']>

interface StatusConfig {
  variant: Variant
  label: string
  dotColor?: string
}

const STATUS_CONFIGS: Record<string, StatusConfig> = {
  // Order statuses
  ORDER_PENDING: { variant: 'warning', label: 'Chờ xác nhận', dotColor: 'bg-amber-500' },
  ORDER_CONFIRMED: { variant: 'info', label: 'Đã xác nhận', dotColor: 'bg-blue-500' },
  ORDER_SHIPPING: { variant: 'purple', label: 'Đang giao hàng', dotColor: 'bg-purple-500' },
  ORDER_DELIVERED: { variant: 'success', label: 'Đã giao hàng', dotColor: 'bg-emerald-500' },
  ORDER_CANCELLED: { variant: 'destructive', label: 'Đã huỷ', dotColor: 'bg-rose-500' },

  // User statuses
  USER_ACTIVE: { variant: 'success', label: 'Đang hoạt động', dotColor: 'bg-emerald-500' },
  USER_BLOCKED: { variant: 'destructive', label: 'Đã khoá', dotColor: 'bg-rose-500' },
  USER_LOCKED: { variant: 'destructive', label: 'Đã khoá', dotColor: 'bg-rose-500' },

  // Document indexing statuses
  DOCUMENT_INDEXED: { variant: 'success', label: 'Đã lập chỉ mục', dotColor: 'bg-emerald-500' },
  DOCUMENT_INDEXING: { variant: 'info', label: 'Đang lập chỉ mục', dotColor: 'bg-blue-500' },
  DOCUMENT_FAILED: { variant: 'destructive', label: 'Lỗi chỉ mục', dotColor: 'bg-rose-500' },
  DOCUMENT_PENDING: { variant: 'warning', label: 'Chờ xử lý', dotColor: 'bg-amber-500' },

  // Generic statuses fallback
  ACTIVE: { variant: 'success', label: 'Hoạt động', dotColor: 'bg-emerald-500' },
  APPROVED: { variant: 'success', label: 'Đã duyệt', dotColor: 'bg-emerald-500' },
  DELIVERED: { variant: 'success', label: 'Đã giao hàng', dotColor: 'bg-emerald-500' },
  COMPLETED: { variant: 'success', label: 'Hoàn tất', dotColor: 'bg-emerald-500' },
  CONFIRMED: { variant: 'info', label: 'Đã xác nhận', dotColor: 'bg-blue-500' },
  SHIPPING: { variant: 'purple', label: 'Đang giao', dotColor: 'bg-purple-500' },
  PENDING: { variant: 'warning', label: 'Chờ xử lý', dotColor: 'bg-amber-500' },
  PROCESSING: { variant: 'warning', label: 'Đang xử lý', dotColor: 'bg-amber-500' },
  LOCKED: { variant: 'destructive', label: 'Đã khoá', dotColor: 'bg-rose-500' },
  BLOCKED: { variant: 'destructive', label: 'Đã khoá', dotColor: 'bg-rose-500' },
  REJECTED: { variant: 'destructive', label: 'Đã từ chối', dotColor: 'bg-rose-500' },
  CANCELLED: { variant: 'destructive', label: 'Đã huỷ', dotColor: 'bg-rose-500' },
  FAILED: { variant: 'destructive', label: 'Thất bại', dotColor: 'bg-rose-500' },
  INDEXED: { variant: 'success', label: 'Đã lập chỉ mục', dotColor: 'bg-emerald-500' },

  // Book skill levels
  BEGINNER: { variant: 'info', label: 'Cơ bản' },
  INTERMEDIATE: { variant: 'purple', label: 'Trung cấp' },
  ADVANCED: { variant: 'warning', label: 'Nâng cao' },
  ALL_LEVELS: { variant: 'secondary', label: 'Mọi trình độ' },
}

interface StatusBadgeProps {
  status: string | null | undefined
  type?: 'order' | 'user' | 'document' | 'level'
  className?: string
  showDot?: boolean
}

export function StatusBadge({ status, type, className, showDot = true }: StatusBadgeProps) {
  if (!status) return null

  const key = type ? `${type.toUpperCase()}_${status}` : status
  const config = STATUS_CONFIGS[key] ?? STATUS_CONFIGS[status]

  if (config) {
    return (
      <Badge
        variant={config.variant}
        className={cn('gap-1.5 rounded-md px-2 py-0.5 font-medium tracking-normal', className)}
      >
        {showDot && config.dotColor && (
          <span className={cn('h-1.5 w-1.5 rounded-full shrink-0', config.dotColor)} aria-hidden="true" />
        )}
        <span>{config.label}</span>
      </Badge>
    )
  }

  return (
    <Badge
      variant="secondary"
      className={cn('rounded-md px-2 py-0.5 font-medium tracking-normal', className)}
    >
      {enumLabel(status)}
    </Badge>
  )
}
