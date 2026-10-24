import { type ReactNode } from 'react'
import { cn } from '@/lib/utils.ts'

interface TooltipProps {
  content: ReactNode
  children: ReactNode
  side?: 'top' | 'bottom'
  ariaLabel?: string
  className?: string
}

/** Tooltip gọn nhẹ bằng CSS thuần — hiện popup khi hover/focus (trong ô có relative parent). */
export function Tooltip({ content, children, side = 'top', ariaLabel, className }: TooltipProps) {
  return (
    <span
      tabIndex={0}
      aria-label={ariaLabel}
      className={cn('group relative inline-flex focus:outline-none', className)}
    >
      {children}
      <span
        role="tooltip"
        className={cn(
          'pointer-events-none absolute left-1/2 z-50 w-max max-w-[300px] -translate-x-1/2 whitespace-pre-wrap rounded-md border border-border bg-background px-2.5 py-1.5 text-xs leading-relaxed text-foreground shadow-lg',
          'opacity-0 transition-opacity duration-150 group-hover:opacity-100 group-focus-visible:opacity-100',
          side === 'top' ? 'bottom-full mb-2' : 'top-full mt-2',
        )}
      >
        {content}
      </span>
    </span>
  )
}