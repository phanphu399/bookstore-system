interface AiStreamingAnswerProps {
  /** Chữ đã nhận dần từ LLM (bản xem trước; sẽ được thay bằng phản hồi đầy đủ). */
  text: string
  /** Trạng thái tiến độ hiện tại (vd "Đang phân tích…") hiển thị nhỏ bên dưới. */
  statusText?: string | null
}

/**
 * Khối trả lời đang stream: hiển thị chữ hiện dần từ LLM kèm con trỏ nhấp nháy, để
 * người dùng thấy phản hồi ngay thay vì chờ trọn thời gian sinh. Khi event `done` tới,
 * lượt này được thay bằng {@link AiAnswerBlock} đầy đủ (cards + phân tích).
 */
export function AiStreamingAnswer({ text, statusText }: AiStreamingAnswerProps) {
  return (
    <div className="space-y-2 animate-in fade-in duration-200">
      <div className="max-w-3xl whitespace-pre-wrap rounded-2xl rounded-tl-xs bg-card border border-border/70 px-4 py-3 text-sm text-foreground shadow-2xs leading-relaxed">
        {text}
        <span className="ml-0.5 inline-block h-4 w-1.5 translate-y-0.5 animate-pulse rounded-sm bg-[#3155E8]" />
      </div>
      <div className="flex items-center gap-1.5 text-[11px] text-muted-foreground">
        <span className="h-1.5 w-1.5 rounded-full bg-[#3155E8] animate-bounce [animation-delay:-0.3s]" />
        <span className="h-1.5 w-1.5 rounded-full bg-[#3155E8] animate-bounce [animation-delay:-0.15s]" />
        <span className="h-1.5 w-1.5 rounded-full bg-[#3155E8] animate-bounce" />
        <span className="font-medium">{statusText || 'Novera AI đang hoàn thiện câu trả lời…'}</span>
      </div>
    </div>
  )
}
