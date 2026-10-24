import { Star } from 'lucide-react'
import { cn } from '@/lib/utils.ts'

export interface RatingStarsProps {
  value: number
  count?: number
  className?: string
  showValue?: boolean
  compact?: boolean
}

/** Hiển thị điểm đánh giá (read-only). Hỗ trợ compact mode cho card sách nhỏ. */
export function RatingStars({ value, count, className, showValue = true, compact = false }: RatingStarsProps) {
  if (compact) {
    return (
      <div className={cn('inline-flex items-center gap-1 text-xs shrink-0', className)}>
        <Star className="h-3.5 w-3.5 fill-amber-400 text-amber-400 shrink-0" aria-hidden="true" />
        <span className="font-bold text-foreground text-xs leading-none">
          {value > 0 ? value.toFixed(1) : '—'}
        </span>
        {count != null && count > 0 && (
          <span className="text-[11px] text-muted-foreground leading-none">
            ({count})
          </span>
        )}
      </div>
    )
  }

  const rounded = Math.round(value)
  return (
    <div className={cn('flex items-center gap-1', className)}>
      <div className="flex" aria-hidden="true">
        {Array.from({ length: 5 }).map((_, index) => (
          <Star
            key={index}
            className={cn(
              'h-3.5 w-3.5',
              index < rounded ? 'fill-amber-400 text-amber-400' : 'text-muted-foreground/40',
            )}
          />
        ))}
      </div>
      {showValue && (
        <span className="text-xs text-muted-foreground">
          {value > 0 ? value.toFixed(1) : '—'}
          {count != null && count > 0 && ` (${count})`}
        </span>
      )}
    </div>
  )
}

export interface RatingInputProps {
  value: number
  onChange: (value: number) => void
  error?: string
}

/** Chọn số sao trong form đánh giá. */
export function RatingInput({ value, onChange, error }: RatingInputProps) {
  return (
    <div className="space-y-1">
      <div className="flex gap-1" role="radiogroup" aria-label="Số sao">
        {Array.from({ length: 5 }).map((_, index) => {
          const star = index + 1
          return (
            <button
              key={star}
              type="button"
              role="radio"
              aria-checked={value === star}
              aria-label={`${star} sao`}
              onClick={() => onChange(star)}
              className="rounded p-0.5 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
            >
              <Star
                className={cn(
                  'h-6 w-6',
                  star <= value ? 'fill-amber-400 text-amber-400' : 'text-muted-foreground/40',
                )}
              />
            </button>
          )
        })}
      </div>
      {error && (
        <p className="text-xs text-destructive" role="alert">
          {error}
        </p>
      )}
    </div>
  )
}
