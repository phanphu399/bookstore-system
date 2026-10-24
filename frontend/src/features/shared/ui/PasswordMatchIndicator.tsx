import { CheckCircle2, XCircle } from 'lucide-react'
import { cn } from '@/lib/utils.ts'
import { confirmMatchRatio } from '@/lib/password.ts'

/** Thanh tiến độ + dấu tick bên ô "Xác nhận mật khẩu" (docs/06 §3.1, §3.2). */
export function PasswordMatchIndicator({ password, confirm }: { password: string; confirm: string }) {
  if (!password || !confirm) return null
  const matched = password === confirm
  const pct = matched ? 100 : Math.round(confirmMatchRatio(password, confirm) * 100)

  return (
    <div className="space-y-1.5 pt-0.5">
      <div
        className="h-1.5 w-full overflow-hidden rounded-full bg-muted"
        role="progressbar"
        aria-valuemin={0}
        aria-valuemax={100}
        aria-valuenow={pct}
        aria-label="Mức khớp mật khẩu xác nhận"
      >
        <div
          className={cn('h-full rounded-full transition-all', matched ? 'bg-green-500' : 'bg-orange-400')}
          style={{ width: `${Math.max(pct, 6)}%` }}
        />
      </div>
      <p
        className={cn(
          'flex items-center gap-1.5 text-xs font-semibold',
          matched ? 'text-green-600' : 'text-orange-600',
        )}
      >
        {matched ? <CheckCircle2 className="h-3.5 w-3.5" /> : <XCircle className="h-3.5 w-3.5" />}
        {matched ? 'Mật khẩu xác nhận khớp' : `Mật khẩu xác nhận mới khớp ${pct}%`}
      </p>
    </div>
  )
}