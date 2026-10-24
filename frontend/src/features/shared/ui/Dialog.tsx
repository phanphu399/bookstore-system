import { useEffect, useId, useState, type ReactNode } from 'react'
import { createPortal } from 'react-dom'
import { X } from 'lucide-react'
import { cn } from '@/lib/utils.ts'

export interface DialogProps {
  open: boolean
  onClose: () => void
  title?: ReactNode
  description?: string
  children?: ReactNode
  footer?: ReactNode
  className?: string
  /** `false` khi nội dung tự co giãn theo khung (VD iframe xem trước) — tránh lồng cuộn. */
  scrollable?: boolean
}

/**
 * Ngăn xếp hộp thoại đang mở. Popup có thể lồng nhau (VD form sách → khung xem
 * trước cửa hàng): chỉ hộp trên cùng nhận phím Esc và nằm cao hơn các hộp
 * bên dưới, nếu không Esc sẽ đóng sạch cả hai cùng lúc.
 */
const openDialogs: string[] = []

/** Hộp thoại accessible tối giản (ESC + overlay + aria). */
export function Dialog({
  open,
  onClose,
  title,
  description,
  children,
  footer,
  className,
  scrollable = true,
}: DialogProps) {
  const reactId = useId()
  const [depth, setDepth] = useState(0)

  useEffect(() => {
    if (!open) return
    openDialogs.push(reactId)
    setDepth(openDialogs.length)

    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape' && openDialogs[openDialogs.length - 1] === reactId) onClose()
    }
    document.addEventListener('keydown', onKeyDown)
    const previousOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    return () => {
      document.removeEventListener('keydown', onKeyDown)
      document.body.style.overflow = previousOverflow
      const index = openDialogs.indexOf(reactId)
      if (index >= 0) openDialogs.splice(index, 1)
    }
  }, [open, onClose, reactId])

  if (!open) return null

  return createPortal(
    <div
      className="fixed inset-0 flex items-center justify-center p-2 sm:p-4"
      style={{ zIndex: 70 + depth * 10 }}
    >
      <button
        type="button"
        aria-label="Đóng hộp thoại"
        className="absolute inset-0 cursor-default bg-black/50"
        onClick={onClose}
      />
      <div
        role="dialog"
        aria-modal="true"
        aria-label={typeof title === 'string' ? title : undefined}
        className={cn(
          // dvh = chiều cao khung nhìn thật, co theo thanh công cụ trên điện thoại.
          'relative z-10 flex max-h-[90dvh] w-full max-w-lg flex-col rounded-xl border bg-background p-5 shadow-2xl',
          scrollable ? 'overflow-y-auto' : 'overflow-hidden',
          className,
        )}
      >
        <div className="mb-4 flex shrink-0 items-start justify-between gap-4">
          <div className="space-y-1 flex-1 min-w-0">
            {title && (typeof title === 'string' ? <h2 className="text-lg font-semibold leading-tight">{title}</h2> : title)}
            {description && <p className="text-sm text-muted-foreground">{description}</p>}
          </div>
          <button
            type="button"
            onClick={onClose}
            className="rounded-md p-1 text-muted-foreground hover:bg-accent hover:text-foreground"
            aria-label="Đóng"
          >
            <X className="h-4 w-4" />
          </button>
        </div>
        {children}
        {footer && <div className="mt-5 flex shrink-0 justify-end gap-2">{footer}</div>}
      </div>
    </div>,
    document.body,
  )
}
