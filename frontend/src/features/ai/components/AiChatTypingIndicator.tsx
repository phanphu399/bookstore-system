interface AiChatTypingIndicatorProps {
  statusText?: string | null
}

/**
 * Hiệu ứng Typing Animation & Skeleton Card khi AI đang xử lý:
 * - Không hiển thị avatar bên trong (vì khối cha AiAssistantPage đã có AI avatar đại diện bên trái)
 * - Dấu 3 chấm nhảy múa (staggered bounce typing animation) kèm trạng thái thời gian thực
 * - Skeleton tải trước khớp kích thước thẻ sách tinh gọn mới
 */
export function AiChatTypingIndicator({ statusText }: AiChatTypingIndicatorProps) {
  return (
    <div className="space-y-3.5 animate-in fade-in duration-300">
      {/* Typing Bubble duy nhất (Không có avatar thừa) */}
      <div className="inline-flex items-center gap-2.5 rounded-2xl rounded-tl-xs bg-muted/60 border border-border/60 px-4 py-2.5 text-xs text-muted-foreground shadow-2xs backdrop-blur-md">
        {/* Staggered bouncing typing dots */}
        <div className="flex items-center gap-1.5 py-0.5">
          <span className="h-2 w-2 rounded-full bg-[#3155E8] animate-bounce [animation-delay:-0.3s]" />
          <span className="h-2 w-2 rounded-full bg-[#3155E8] animate-bounce [animation-delay:-0.15s]" />
          <span className="h-2 w-2 rounded-full bg-[#3155E8] animate-bounce" />
        </div>

        <span className="font-medium text-foreground/85">
          {statusText || 'Novera AI đang phân tích và tìm sách phù hợp…'}
        </span>
      </div>

      {/* Loading Skeleton cho các Card sách Netflix đang tải: Co giãn mượt mà */}
      <div className="flex sm:grid sm:grid-cols-2 xl:grid-cols-3 gap-2.5 sm:gap-4 overflow-x-auto no-scrollbar max-w-4xl pb-1">
        {Array.from({ length: 2 }).map((_, i) => (
          <div
            key={i}
            className="w-[195px] shrink-0 sm:w-auto rounded-2xl border border-border/60 bg-card p-2.5 sm:p-3 space-y-2 shadow-xs animate-pulse"
          >
            <div className="h-32 sm:h-44 w-full rounded-xl bg-muted/70" />
            <div className="h-3.5 w-3/4 rounded-md bg-muted" />
            <div className="h-3 w-1/2 rounded-md bg-muted/60" />
            <div className="h-7 w-full rounded-lg bg-[#3155E8]/10" />
          </div>
        ))}
      </div>
    </div>
  )
}
