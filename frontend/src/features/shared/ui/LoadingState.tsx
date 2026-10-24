import { cn } from '@/lib/utils.ts'
import { Spinner } from '@/features/shared/ui/Spinner.tsx'

export interface LoadingStateProps {
  /** Nhãn trạng thái (VD: "Đang tải danh sách sách…"). */
  label?: string
  /** Mô tả phụ (VD: tiến trình, mẹo chờ). */
  description?: string
  className?: string
}

/**
 * Trạng thái loading đồng nhất cho vùng content (card-level), theo cú pháp của
 * EmptyState/ErrorState: label + description + hành động tùy chọn ở call-site.
 * Dùng Spinner sẵn có (không nhân đôi component), giữ token màu hiện có.
 */
export function LoadingState({ label = 'Đang tải…', description, className }: LoadingStateProps) {
  return (
    <div
      role="status"
      aria-busy="true"
      aria-live="polite"
      className={cn(
        'flex flex-col items-center justify-center gap-3 rounded-lg border border-transparent bg-transparent px-4 py-14 text-center',
        className,
      )}
    >
      <Spinner className="h-6 w-6 text-muted-foreground" />
      <div className="space-y-1">
        <p className="font-medium">{label}</p>
        {description && <p className="text-sm text-muted-foreground">{description}</p>}
      </div>
    </div>
  )
}
