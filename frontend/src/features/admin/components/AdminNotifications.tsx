import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { Bell, ShoppingBag } from 'lucide-react'
import { adminApi } from '@/api/admin.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { cn } from '@/lib/utils.ts'

/**
 * Chuông thông báo admin — đếm thật từ /admin/notifications
 * (số đơn chờ xác nhận), tự làm mới mỗi 60 giây.
 */
export function AdminNotifications() {
  const containerRef = useRef<HTMLDivElement>(null)
  const [open, setOpen] = useState(false)

  const notifications = useQuery({
    queryKey: queryKeys.notifications,
    queryFn: adminApi.notifications,
    refetchInterval: 60_000,
  })

  const total = notifications.data?.pendingOrders ?? 0

  useEffect(() => {
    if (!open) return
    const onPointerDown = (event: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setOpen(false)
      }
    }
    document.addEventListener('pointerdown', onPointerDown)
    return () => document.removeEventListener('pointerdown', onPointerDown)
  }, [open])

  return (
    <div ref={containerRef} className="relative">
      <button
        type="button"
        onClick={() => setOpen((value) => !value)}
        title={total > 0 ? `${total} việc cần xử lý` : 'Thông báo hệ thống'}
        aria-label={total > 0 ? `Thông báo: ${total} việc cần xử lý` : 'Thông báo hệ thống'}
        className={cn(
          'relative rounded-full border p-2 text-muted-foreground transition-colors hover:text-foreground',
          open ? 'border-primary/60 bg-muted text-foreground' : 'border-border/70 hover:bg-muted',
        )}
      >
        <Bell className="h-4 w-4" />
        {total > 0 && (
          <span className="absolute -right-1 -top-1 flex h-4 min-w-4 items-center justify-center rounded-full bg-rose-500 px-1 text-[10px] font-bold text-white ring-2 ring-background">
            {total > 9 ? '9+' : total}
          </span>
        )}
      </button>

      {open && (
        <div className="absolute right-0 top-full z-50 mt-2 w-80 overflow-hidden rounded-2xl border border-border/80 bg-popover text-popover-foreground shadow-2xl">
          <div className="flex items-center justify-between border-b border-border/70 px-4 py-2.5">
            <p className="text-xs font-semibold">Thông báo hệ thống</p>
            <span className="rounded-full bg-muted px-2 py-0.5 text-[10px] font-medium text-muted-foreground">
              Cập nhật mỗi 60 giây
            </span>
          </div>

          {total === 0 ? (
            <p className="px-4 py-6 text-center text-xs text-muted-foreground">
              Không có việc nào cần xử lý.
            </p>
          ) : (
            <div className="grid gap-1 p-2">
              <Link
                to="/admin/orders?status=PENDING"
                onClick={() => setOpen(false)}
                className={cn(
                  'flex items-center gap-3 rounded-xl px-3 py-2.5 transition-colors hover:bg-muted/70',
                  total === 0 && 'pointer-events-none opacity-45',
                )}
              >
                <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-amber-500/15 text-amber-600 dark:text-amber-400">
                  <ShoppingBag className="h-4 w-4" />
                </span>
                <span className="flex-1">
                  <span className="block text-sm font-semibold">Đơn hàng chờ xác nhận</span>
                  <span className="block text-[11px] text-muted-foreground">Cần duyệt trạng thái PENDING</span>
                </span>
                <span className="shrink-0 rounded-full bg-amber-500/15 px-2 py-0.5 text-xs font-bold text-amber-600 dark:text-amber-400">
                  {total}
                </span>
              </Link>
            </div>
          )}
        </div>
      )}
    </div>
  )
}