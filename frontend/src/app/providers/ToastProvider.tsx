import { useCallback, useMemo, useRef, useState, type ReactNode } from 'react'
import { AlertCircle, CheckCircle2, Info, X } from 'lucide-react'
import {
  ToastContext,
  type ToastItem,
  type ToastOptions,
} from '@/app/context/toast-context.ts'
import { cn } from '@/lib/utils.ts'

const VARIANTS = {
  default: 'border-border bg-background',
  success: 'border-emerald-200 bg-emerald-50 text-emerald-900',
  destructive: 'border-destructive/30 bg-destructive/10 text-destructive',
} as const

function ToastIcon({ variant }: { variant: ToastOptions['variant'] }) {
  if (variant === 'success') return <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0" />
  if (variant === 'destructive') return <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
  return <Info className="mt-0.5 h-4 w-4 shrink-0" />
}

/** Provider toast toàn cục (docs 05 §5: error handling + toast). */
export function ToastProvider({ children }: { children: ReactNode }) {
  const [toasts, setToasts] = useState<ToastItem[]>([])
  const counter = useRef(0)

  const dismiss = useCallback((id: number) => {
    setToasts((current) => current.filter((toast) => toast.id !== id))
  }, [])

  const toast = useCallback(
    (options: ToastOptions) => {
      const id = ++counter.current
      const item: ToastItem = { duration: 4000, variant: 'default', ...options, id }
      setToasts((current) => [...current, item])
      if (item.duration && item.duration > 0) {
        window.setTimeout(() => dismiss(id), item.duration)
      }
    },
    [dismiss],
  )

  const value = useMemo(
    () => ({
      toast,
      success: (title: string, description?: string) =>
        toast({ title, description, variant: 'success' }),
      error: (title: string, description?: string) =>
        toast({ title, description, variant: 'destructive' }),
      dismiss,
    }),
    [toast, dismiss],
  )

  return (
    <ToastContext.Provider value={value}>
      {children}
      <div className="pointer-events-none fixed inset-x-0 top-4 z-[100] flex flex-col items-center gap-2 px-4 sm:items-end sm:px-6">
        {toasts.map((item) => (
          <div
            key={item.id}
            role="status"
            className={cn(
              'pointer-events-auto flex w-full max-w-sm gap-3 rounded-lg border p-4 text-sm shadow-lg',
              VARIANTS[item.variant ?? 'default'],
            )}
          >
            <ToastIcon variant={item.variant} />
            <div className="flex-1 space-y-1">
              <p className="font-medium">{item.title}</p>
              {item.description && <p className="opacity-90">{item.description}</p>}
            </div>
            <button
              type="button"
              onClick={() => dismiss(item.id)}
              aria-label="Đóng thông báo"
              className="opacity-60 hover:opacity-100"
            >
              <X className="h-4 w-4" />
            </button>
          </div>
        ))}
      </div>
    </ToastContext.Provider>
  )
}
