import { Crown, TrendingUp } from 'lucide-react'
import { formatCurrency } from '@/lib/format.ts'
import { MEMBER_LEVEL_META } from '@/lib/member-level.ts'
import { cn } from '@/lib/utils.ts'
import type { MemberLevel } from '@/types/auth.ts'

interface MemberLevelCardProps {
  level?: MemberLevel | null
  totalSpent?: number | null
  nextLevel?: MemberLevel | null
  nextThreshold?: number | null
  className?: string
}

/**
 * Thẻ hạng thành viên dựa trên tổng chi tiêu các đơn DELIVERED (V59):
 * hiển thị hạng hiện tại, tổng tích luỹ và thanh tiến độ tới hạng kế tiếp.
 */
export function MemberLevelCard({
  level,
  totalSpent,
  nextLevel,
  nextThreshold,
  className,
}: MemberLevelCardProps) {
  const current = level ?? 'BRONZE'
  const meta = MEMBER_LEVEL_META[current]
  const spent = totalSpent ?? 0
  const progress =
    nextLevel && nextThreshold && nextThreshold > 0
      ? Math.min(100, Math.round((spent / nextThreshold) * 100))
      : 100

  return (
    <div className={cn('rounded-2xl border bg-card p-5 shadow-xs space-y-3', className)}>
      <div className="flex items-center justify-between gap-3">
        <div className="flex items-center gap-2">
          <Crown className="h-5 w-5 text-primary" />
          <h2 className="font-bold text-foreground">Hạng thành viên</h2>
        </div>
        <span className={cn('inline-flex items-center gap-1 rounded-full px-3 py-1 text-xs font-bold', meta.className)}>
          {meta.label}
        </span>
      </div>

      <p className="text-sm text-muted-foreground">
        Tổng chi tiêu tích luỹ:{' '}
        <span className="font-semibold text-foreground">{formatCurrency(spent)}</span>
      </p>

      {nextLevel && nextThreshold != null ? (
        <div className="space-y-1.5">
          <div className="h-2 w-full overflow-hidden rounded-full bg-muted">
            <div
              className="h-full rounded-full bg-primary transition-all"
              style={{ width: `${progress}%` }}
            />
          </div>
          <p className="text-xs text-muted-foreground flex items-center gap-1">
            <TrendingUp className="h-3.5 w-3.5" />
            Chi tiêu thêm {formatCurrency(Math.max(nextThreshold - spent, 0))} để lên{' '}
            <span className="font-semibold text-foreground">{MEMBER_LEVEL_META[nextLevel].label}</span>
          </p>
        </div>
      ) : (
        <p className="text-xs text-muted-foreground">Bạn đã ở hạng thành viên cao nhất. Cảm ơn bạn đã đồng hành!</p>
      )}
    </div>
  )
}