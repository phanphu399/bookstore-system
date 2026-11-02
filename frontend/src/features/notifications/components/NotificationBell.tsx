import { useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'framer-motion'
import { Bell, BellRing, Loader2 } from 'lucide-react'
import { notificationsApi } from '@/api/notifications.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { formatRelativeTime } from '@/lib/format.ts'
import { cn } from '@/lib/utils.ts'

/**
 * Chuông thông báo người dùng (docs UC #14):
 * - Badge số chưa đọc (query /me/notifications/unread-count).
 * - Dropdown 20 thông báo mới nhất, bấm → đọc + theo link (đơn hàng).
 * - "Đánh dấu tất cả đã đọc".
 */
export function NotificationBell() {
  const navigate = useNavigate()
  const toast = useToast()
  const queryClient = useQueryClient()
  const [open, setOpen] = useState(false)
  const containerRef = useRef<HTMLDivElement>(null)

  const unread = useQuery({
    queryKey: queryKeys.myNotificationsUnread,
    queryFn: notificationsApi.unreadCount,
    refetchInterval: 60_000,
  })

  const list = useQuery({
    queryKey: queryKeys.myNotifications,
    queryFn: notificationsApi.list,
    enabled: open,
  })

  const items = list.data?.items ?? []
  const unreadCount = list.data?.unreadCount ?? unread.data?.unreadCount ?? 0

  const invalidateAll = () => {
    void queryClient.invalidateQueries({ queryKey: queryKeys.myNotifications })
    void queryClient.invalidateQueries({ queryKey: queryKeys.myNotificationsUnread })
  }

  const markRead = useMutation({
    mutationFn: notificationsApi.markRead,
    onSuccess: invalidateAll,
    onError: () => toast.error('Không thể cập nhật trạng thái đã đọc.'),
  })

  const moveTo = (link: string | null) => {
    setOpen(false)
    if (link) navigate(link)
  }

  useEffect(() => {
    const handlePointerDown = (event: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setOpen(false)
      }
    }
    document.addEventListener('pointerdown', handlePointerDown)
    return () => document.removeEventListener('pointerdown', handlePointerDown)
  }, [])

  return (
    <div ref={containerRef} className="relative">
      <button
        type="button"
        onClick={() => setOpen((prev) => !prev)}
        aria-label={open ? 'Đóng thông báo' : `Thông báo${unreadCount > 0 ? ` (${unreadCount} chưa đọc)` : ''}`}
        title="Thông báo"
        className="relative flex h-10 w-10 items-center justify-center rounded-full hover:bg-muted/80 transition-colors"
      >
        {open ? <BellRing className="h-5 w-5 text-foreground" /> : <Bell className="h-5 w-5 text-foreground" />}
        {unreadCount > 0 && (
          <span className="absolute right-1.5 top-1.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-destructive px-1 text-[10px] font-bold text-destructive-foreground shadow-xs animate-in zoom-in">
            {unreadCount > 99 ? '99+' : unreadCount}
          </span>
        )}
      </button>

      <AnimatePresence>
        {open && (
          <motion.div
            initial={{ opacity: 0, y: 8, scale: 0.98 }}
            animate={{ opacity: 1, y: 0, scale: 1 }}
            exit={{ opacity: 0, y: 8, scale: 0.98 }}
            transition={{ duration: 0.18 }}
            className="absolute right-0 top-full z-50 mt-2 w-[min(90vw,24rem)] overflow-hidden rounded-2xl border border-border/80 bg-popover text-popover-foreground shadow-2xl"
          >
            <div className="flex items-center justify-between border-b border-border/70 px-4 py-3">
              <p className="text-sm font-bold">Thông báo</p>
              {unreadCount > 0 && (
                <button
                  type="button"
                  onClick={() => void notificationsApi.markAllRead().then(invalidateAll)}
                  className="text-[11px] font-semibold text-primary hover:underline"
                >
                  Đánh dấu tất cả đã đọc
                </button>
              )}
            </div>

            <div className="max-h-80 overflow-y-auto">
              {list.isLoading ? (
                <div className="flex items-center justify-center gap-2 px-4 py-8 text-xs text-muted-foreground">
                  <Loader2 className="h-3.5 w-3.5 animate-spin" /> Đang tải…
                </div>
              ) : items.length === 0 ? (
                <p className="px-4 py-8 text-center text-xs text-muted-foreground">
                  Chưa có thông báo nào.
                </p>
              ) : (
                <ul>
                  {items.map((notification) => {
                    const unreadItem = !notification.readAt
                    return (
                      <li key={notification.id} className="border-b border-border/50 last:border-0">
                        <button
                          type="button"
                          onClick={() => {
                            if (unreadItem) markRead.mutate(notification.id)
                            moveTo(notification.link)
                          }}
                          className="flex w-full items-start gap-3 px-4 py-3 text-left transition-colors hover:bg-muted/60"
                        >
                          <span
                            className={cn(
                              'mt-1.5 h-2 w-2 shrink-0 rounded-full',
                              unreadItem ? 'bg-primary' : 'bg-muted-foreground/30',
                            )}
                          />
                          <span className="min-w-0 flex-1">
                            <span className="block truncate text-sm font-medium text-foreground">
                              {notification.title}
                            </span>
                            {notification.body && (
                              <span className="mt-0.5 block truncate text-xs text-muted-foreground">
                                {notification.body}
                              </span>
                            )}
                            <span className="mt-1 block text-[10px] text-muted-foreground/70">
                              {formatRelativeTime(notification.createdAt)}
                            </span>
                          </span>
                        </button>
                      </li>
                    )
                  })}
                </ul>
              )}
            </div>

            <button
              type="button"
              onClick={() => {
                setOpen(false)
                navigate('/orders')
              }}
              className="block w-full border-t bg-muted/30 px-4 py-2.5 text-center text-xs font-semibold text-primary hover:bg-primary/10 transition-colors"
            >
              Xem đơn hàng của tôi
            </button>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  )
}