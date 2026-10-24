import type { ReactNode } from 'react'
import { HelpCircle } from 'lucide-react'
import { cn } from '@/lib/utils.ts'
import { Label } from '@/features/shared/ui/Label.tsx'

export interface FieldProps {
  label?: string
  htmlFor?: string
  error?: string
  hint?: ReactNode
  tooltip?: string
  action?: ReactNode
  required?: boolean
  className?: string
  children: ReactNode
}

/** Bọc label + control + thông báo lỗi (docs 05 §5: biểu mẫu accessible). */
export function Field({
  label,
  htmlFor,
  error,
  hint,
  tooltip,
  action,
  required,
  className,
  children,
}: FieldProps) {
  return (
    <div className={cn('space-y-1.5 min-w-0', className)}>
      {(label || action) && (
        <div className="flex flex-wrap items-center justify-between gap-1.5 min-w-0">
          {label ? (
            <div className="flex items-center gap-1.5 min-w-0">
              <Label htmlFor={htmlFor} className="cursor-pointer font-medium text-foreground">
                {label}
                {required && <span className="ml-1 text-destructive">*</span>}
              </Label>
              {tooltip && (
                <span
                  title={tooltip}
                  className="inline-flex cursor-help items-center text-muted-foreground transition-colors hover:text-foreground shrink-0"
                >
                  <HelpCircle className="h-3.5 w-3.5" />
                  <span className="sr-only">{tooltip}</span>
                </span>
              )}
            </div>
          ) : <span />}
          {action && <div className="text-xs shrink-0">{action}</div>}
        </div>
      )}
      {children}
      {hint && !error && <div className="text-xs text-muted-foreground leading-relaxed">{hint}</div>}
      {error && (
        <p className="text-xs font-medium text-destructive" role="alert">
          {error}
        </p>
      )}
    </div>
  )
}

