import { useEffect, useState } from 'react'
import { Bot, X } from 'lucide-react'
import { AiAssistantPage } from '@/features/ai/pages/AiAssistantPage.tsx'
import { cn } from '@/lib/utils.ts'

interface AiChatWidgetProps {
  /** Trạng thái mở có kiểm soát — HomePage mở từ các CTA AI (hero, showcase). */
  open?: boolean
  /** Trạng thái mở ban đầu khi dùng ở chế độ tự quản (kho sách). */
  defaultOpen?: boolean
  /** Câu hỏi tự gửi ngay khi mở (CTA trên trang chủ). */
  prompt?: string
  onOpenChange?: (open: boolean) => void
}

/**
 * Bong bóng chat AI nổi ở góc màn hình (trang chủ + kho sách): bấm là mở ngay
 * trợ lý tư vấn sách, không cần vào tab/ route riêng. Dùng được cho cả khách
 * vãng lai lẫn người đã đăng nhập (backend cho phép advisor không cần phiên).
 */
export function AiChatWidget({
  open: controlledOpen,
  defaultOpen = false,
  prompt,
  onOpenChange,
}: AiChatWidgetProps) {
  const isControlled = controlledOpen !== undefined
  const [uncontrolledOpen, setUncontrolledOpen] = useState(defaultOpen)
  const open = isControlled ? controlledOpen : uncontrolledOpen

  const setOpen = (next: boolean) => {
    if (!isControlled) setUncontrolledOpen(next)
    onOpenChange?.(next)
  }

  // Đóng bằng phím Esc + khoá cuộn nền khi chat đang mở.
  useEffect(() => {
    if (!open) return
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setOpen(false)
    }
    const previousOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    window.addEventListener('keydown', onKeyDown)
    return () => {
      document.body.style.overflow = previousOverflow
      window.removeEventListener('keydown', onKeyDown)
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open])

  return (
    <>
      {/* Bong bóng khởi động — nổi trên thanh điều hướng dưới cùng của mobile */}
      <button
        type="button"
        onClick={() => setOpen(true)}
        aria-label="Mở chat AI tư vấn sách"
        title="Trợ lý AI tư vấn sách"
        className="fixed bottom-24 right-4 z-30 flex h-14 w-14 items-center justify-center rounded-full bg-gradient-to-tr from-[#3155E8] via-indigo-600 to-sky-500 text-white shadow-xl shadow-[#3155E8]/40 ring-4 ring-[#3155E8]/15 transition-transform hover:scale-105 active:scale-95 md:bottom-6 md:right-6"
      >
        <Bot className="h-6 w-6" />
        <span className="absolute -right-0.5 -top-0.5 h-3.5 w-3.5 rounded-full bg-emerald-500 ring-2 ring-background animate-pulse" />
      </button>

      {/* Khung chat: toàn màn hình trên mobile, popup centred trên desktop */}
      {open && (
        <div
          className="fixed inset-0 z-[100] flex items-center justify-center bg-black/60 p-0 backdrop-blur-sm sm:p-4"
          onMouseDown={(event) => {
            if (event.target === event.currentTarget) setOpen(false)
          }}
        >
          <div className="flex h-full w-full flex-col overflow-hidden bg-background shadow-2xl sm:h-[85vh] sm:max-w-5xl sm:rounded-2xl sm:border sm:border-border/80">
            <div className="flex h-12 shrink-0 items-center justify-between gap-2 border-b border-border/70 bg-muted/20 px-4">
              <span className="inline-flex min-w-0 items-center gap-2 text-sm font-bold text-foreground">
                <Bot className="h-4 w-4 shrink-0 text-primary" />
                <span className="truncate">Trợ lý AI tư vấn sách</span>
              </span>
              <button
                type="button"
                onClick={() => setOpen(false)}
                aria-label="Đóng chat AI"
                className={cn(
                  'flex h-8 w-8 shrink-0 items-center justify-center rounded-lg text-muted-foreground',
                  'transition-colors hover:bg-muted hover:text-foreground',
                )}
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <div className="min-h-0 flex-1">
              <AiAssistantPage variant="embed" initialPrompt={prompt} />
            </div>
          </div>
        </div>
      )}
    </>
  )
}
