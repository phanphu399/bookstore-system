import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Lock, MessageSquarePlus, Send, Trash2 } from 'lucide-react'
import { ordersApi } from '@/api/orders.ts'
import { errorMessage } from '@/api/client.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { formatDateTime } from '@/lib/format.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { AdminButton } from '@/features/admin/ui/AdminButton.tsx'
import { Textarea } from '@/features/shared/ui/Textarea.tsx'

const MAX_LENGTH = 1000

/**
 * Ghi chú nội bộ của đơn (chỉ admin thấy).
 *
 * <p>Khác với `note` của đơn — vốn là lời nhắn khách gõ lúc đặt hàng — đây là kênh
 * bàn giao giữa các ca: "Khách hẹn giao sau 17h", "Đã gọi nhưng không nghe máy",
 * "Xuất kho thiếu 1 cuốn, đã bù". Ghi chú có tên người ghi và mốc thời gian để khi
 * có khiếu nại ai cũng tra được ra người đã xử lý.
 */
export function OrderInternalNotesPanel({ orderId }: { orderId: string }) {
  const queryClient = useQueryClient()
  const toast = useToast()
  const [draft, setDraft] = useState('')

  const notesKey = queryKeys.adminOrderNotes(orderId)
  const notes = useQuery({
    queryKey: notesKey,
    queryFn: () => ordersApi.listInternalNotes(orderId),
    enabled: Boolean(orderId),
  })

  const invalidate = () => queryClient.invalidateQueries({ queryKey: notesKey })

  const addNote = useMutation({
    mutationFn: (content: string) => ordersApi.addInternalNote(orderId, content),
    onSuccess: () => {
      setDraft('')
      toast.success('Đã lưu ghi chú nội bộ')
      void invalidate()
    },
    onError: (error) => toast.error('Không thể lưu ghi chú', errorMessage(error)),
  })

  const deleteNote = useMutation({
    mutationFn: (noteId: string) => ordersApi.deleteInternalNote(orderId, noteId),
    onSuccess: () => {
      toast.success('Đã xoá ghi chú')
      void invalidate()
    },
    onError: (error) => toast.error('Không thể xoá ghi chú', errorMessage(error)),
  })

  const trimmed = draft.trim()
  const canSubmit = trimmed.length > 0 && trimmed.length <= MAX_LENGTH && !addNote.isPending

  return (
    <div className="rounded-2xl border border-border/80 bg-card shadow-xs">
      <div className="flex items-center justify-between gap-3 border-b border-border/60 bg-amber-500/5 px-5 py-3.5">
        <span className="flex items-center gap-2 text-sm font-bold text-foreground">
          <Lock className="h-4 w-4 text-amber-600 dark:text-amber-400" />
          Ghi chú nội bộ
          <span className="rounded-md bg-amber-500/15 px-1.5 py-0.5 text-[10px] font-bold tracking-wide text-amber-700 uppercase dark:text-amber-300">
            Khách không thấy
          </span>
        </span>
        <span className="text-xs font-semibold text-muted-foreground">
          {notes.data?.length ?? 0} ghi chú
        </span>
      </div>

      <div className="space-y-4 p-5">
        {/* Danh sách ghi chú, mới nhất trước */}
        {notes.isLoading ? (
          <div className="space-y-2">
            <div className="h-12 animate-pulse rounded-xl bg-muted/50" />
            <div className="h-12 animate-pulse rounded-xl bg-muted/50" />
          </div>
        ) : notes.isError ? (
          <p className="text-xs text-destructive">
            Không tải được ghi chú: {errorMessage(notes.error)}
          </p>
        ) : (notes.data?.length ?? 0) === 0 ? (
          <p className="flex items-start gap-2 rounded-xl bg-muted/30 px-3 py-3 text-xs text-muted-foreground">
            <MessageSquarePlus className="mt-0.5 h-4 w-4 shrink-0" />
            Chưa có ghi chú nào. Ghi lại thông tin bàn giao giữa các ca ở đây để người
            trực sau không phải gọi lại khách.
          </p>
        ) : (
          <ul className="space-y-2.5">
            {notes.data?.map((note) => (
              <li
                key={note.id}
                className="group rounded-xl border border-border/60 bg-muted/20 px-3.5 py-3"
              >
                <div className="flex items-start justify-between gap-3">
                  <p className="text-xs leading-relaxed whitespace-pre-line text-foreground">
                    {note.content}
                  </p>
                  <button
                    type="button"
                    onClick={() => deleteNote.mutate(note.id)}
                    disabled={deleteNote.isPending}
                    aria-label="Xoá ghi chú này"
                    title="Xoá ghi chú"
                    className="shrink-0 rounded-md p-1 text-muted-foreground transition-colors hover:bg-destructive/10 hover:text-destructive disabled:opacity-50"
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                  </button>
                </div>
                <p className="mt-1.5 text-[11px] text-muted-foreground">
                  <span className="font-semibold text-foreground/80">
                    {note.authorEmail ?? 'Nhân viên'}
                  </span>{' '}
                  · {formatDateTime(note.createdAt)}
                </p>
              </li>
            ))}
          </ul>
        )}

        {/* Ô nhập ghi chú mới */}
        <form
          className="space-y-2.5 border-t border-border/60 pt-4"
          onSubmit={(event) => {
            event.preventDefault()
            if (canSubmit) addNote.mutate(trimmed)
          }}
        >
          <Textarea
            value={draft}
            onChange={(event) => setDraft(event.target.value.slice(0, MAX_LENGTH))}
            placeholder="VD: Khách hẹn giao sau 17h, nhắc gọi trước 15 phút…"
            rows={3}
            aria-label="Nội dung ghi chú nội bộ"
            className="resize-y rounded-xl text-xs leading-relaxed"
          />
          <div className="flex items-center justify-between gap-3">
            <span className="text-[11px] text-muted-foreground">
              {draft.length}/{MAX_LENGTH} ký tự
            </span>
            <AdminButton
              type="submit"
              size="sm"
              variant="default"
              disabled={!canSubmit}
              loading={addNote.isPending}
              className="gap-1.5 rounded-xl font-semibold"
            >
              <Send className="h-3.5 w-3.5" />
              Lưu ghi chú
            </AdminButton>
          </div>
        </form>
      </div>
    </div>
  )
}
