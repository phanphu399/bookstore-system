import { AlertTriangle } from 'lucide-react'
import { cn } from '@/lib/utils.ts'
import { passwordStrength } from '@/lib/password.ts'

/** Thanh độ mạnh mật khẩu + gợi ý bổ sung dưới ô nhập (docs/06 §3.1). */
export function PasswordStrengthMeter({ password }: { password: string }) {
  const strength = passwordStrength(password)
  if (!password) return null

  return (
    <div className="space-y-1.5 pt-0.5">
      <div className="flex items-center gap-1.5" aria-hidden="true">
        {[1, 2, 3, 4, 5].map((i) => (
          <span
            key={i}
            className={cn('h-1.5 flex-1 rounded-full transition-colors', i <= strength.score ? strength.color : 'bg-muted')}
          />
        ))}
      </div>
      <p className={cn('text-xs font-semibold', strength.textColor)}>
        Độ mạnh: {strength.label}
      </p>
      {strength.suggestions.length > 0 && (
        <ul className="space-y-1">
          {strength.suggestions.map((suggestion) => (
            <li key={suggestion} className="flex items-start gap-1.5 text-xs text-muted-foreground">
              <AlertTriangle className="mt-0.5 h-3 w-3 shrink-0" aria-hidden="true" />
              <span>{suggestion}</span>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}