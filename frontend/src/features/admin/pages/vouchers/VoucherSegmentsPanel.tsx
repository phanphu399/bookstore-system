import { useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Plus, Users } from 'lucide-react'
import { errorMessage } from '@/api/client.ts'
import { vouchersApi } from '@/api/vouchers.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { AdminButton } from '@/features/admin/ui/AdminButton.tsx'
import { Badge } from '@/features/shared/ui/Badge.tsx'
import { ConfirmDialog } from '@/features/shared/ui/ConfirmDialog.tsx'
import { Dialog } from '@/features/shared/ui/Dialog.tsx'
import { EmptyState } from '@/features/shared/ui/EmptyState.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { Field } from '@/features/shared/ui/Field.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { Textarea } from '@/features/shared/ui/Textarea.tsx'
import { formatNumber } from '@/lib/format.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import type { SegmentSummary } from '@/types/voucher.ts'

/** Màu badge gợi ý — backend chỉ nhận tên chữ thường theo quy ước Tailwind. */
const COLOR_OPTIONS = ['emerald', 'blue', 'purple', 'amber', 'rose', 'slate'] as const

/**
 * Quản lý phân khúc khách hàng — nền tảng cho quy tắc nhắm mã: admin gom nhóm khách rồi gắn
 * vào chiến dịch dưới dạng "chỉ nhóm này" hoặc "loại trừ nhóm này".
 */
export function VoucherSegmentsPanel() {
  const toast = useToast()
  const queryClient = useQueryClient()

  const segments = useQuery({
    queryKey: queryKeys.adminVoucherSegments,
    queryFn: () => vouchersApi.listSegments(),
  })

  const [editing, setEditing] = useState<SegmentSummary | null>(null)
  const [open, setOpen] = useState(false)
  const [pendingDelete, setPendingDelete] = useState<SegmentSummary | null>(null)

  const remove = useMutation({
    mutationFn: (id: string) => vouchersApi.deleteSegment(id),
    onSuccess: () => {
      toast.success('Đã xoá phân khúc')
      setPendingDelete(null)
      void queryClient.invalidateQueries({ queryKey: queryKeys.adminVoucherSegments })
    },
    onError: (error) => {
      setPendingDelete(null)
      toast.error('Không xoá được phân khúc', errorMessage(error))
    },
  })

  const invalidate = () => queryClient.invalidateQueries({ queryKey: queryKeys.adminVoucherSegments })

  if (segments.isLoading) {
    return <p className="py-8 text-center text-sm text-muted-foreground">Đang tải phân khúc…</p>
  }

  if (segments.isError) {
    return <ErrorState error={segments.error} onRetry={() => segments.refetch()} />
  }

  const items = segments.data ?? []

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="space-y-1">
          <h2 className="text-lg font-semibold">Phân khúc khách hàng</h2>
          <p className="text-sm text-muted-foreground">
            Gom nhóm khách để nhắm mã giảm giá. Quy tắc “loại trừ” luôn thắng quy tắc “chỉ nhóm này”.
          </p>
        </div>
        <AdminButton
          className="gap-1.5 rounded-xl"
          onClick={() => {
            setEditing(null)
            setOpen(true)
          }}
        >
          <Plus className="h-4 w-4" /> Thêm phân khúc
        </AdminButton>
      </div>

      {items.length === 0 ? (
        <EmptyState
          icon={Users}
          title="Chưa có phân khúc nào"
          description="Tạo phân khúc đầu tiên — ví dụ “Khách hàng quen” — rồi gắn vào chiến dịch voucher."
        />
      ) : (
        <ul className="grid grid-cols-1 gap-3 md:grid-cols-2 xl:grid-cols-3">
          {items.map((segment) => (
            <li key={segment.id} className="flex flex-col gap-2 rounded-xl border bg-card p-3.5 shadow-2xs">
              <div className="flex items-start justify-between gap-2">
                <div className="min-w-0">
                  <p className="truncate font-semibold">{segment.name}</p>
                  {segment.description && (
                    <p className="mt-0.5 line-clamp-2 text-xs text-muted-foreground">{segment.description}</p>
                  )}
                </div>
                {segment.color && (
                  <Badge variant="secondary" className="shrink-0">
                    {segment.color}
                  </Badge>
                )}
              </div>

              <div className="flex items-center justify-between text-xs text-muted-foreground">
                <span className="inline-flex items-center gap-1">
                  <Users className="h-3.5 w-3.5" /> {formatNumber(segment.memberCount)} thành viên
                </span>
              </div>

              <div className="flex justify-end gap-1.5 border-t pt-2">
                <AdminButton
                  variant="ghost"
                  size="sm"
                  className="h-7 px-2.5"
                  onClick={() => {
                    setEditing(segment)
                    setOpen(true)
                  }}
                >
                  Sửa
                </AdminButton>
                <AdminButton
                  variant="ghost"
                  size="sm"
                  disabled={segment.buildMode !== 'manual'}
                  title={segment.buildMode !== 'manual'
                    ? 'Phân khúc tự động — đổi tên hoặc xoá sẽ do hệ thống quản lý'
                    : 'Xoá phân khúc'}
                  className="h-7 px-2.5 text-destructive"
                  onClick={() => setPendingDelete(segment)}
                >
                  Xoá
                </AdminButton>
              </div>
            </li>
          ))}
        </ul>
      )}

      <SegmentDialog
        open={open}
        editing={editing}
        onClose={() => setOpen(false)}
        onSaved={() => {
          setOpen(false)
          void invalidate()
        }}
      />

      <ConfirmDialog
        open={pendingDelete != null}
        title={`Xoá phân khúc ${pendingDelete?.name}?`}
        description="Các mã đang dùng phân khúc này sẽ mất quy tắc. Thành viên trong phân khúc không bị ảnh hưởng."
        confirmLabel="Xác nhận xoá"
        destructive
        loading={remove.isPending}
        onConfirm={() => pendingDelete && remove.mutate(pendingDelete.id)}
        onClose={() => setPendingDelete(null)}
      />
    </div>
  )
}

function SegmentDialog({
  open,
  editing,
  onClose,
  onSaved,
}: {
  open: boolean
  editing: SegmentSummary | null
  onClose: () => void
  onSaved: () => void
}) {
  const toast = useToast()
  const [name, setName] = useState('')
  const [description, setDescription] = useState('')
  const [color, setColor] = useState<string>('emerald')
  const [initializedFor, setInitializedFor] = useState<string | null>(null)
  const [errors, setErrors] = useState<Record<string, string>>({})

  // Reset form đúng một lần mỗi lần mở dialog (kể cả khi đóng mà chưa lưu).
  const key = open ? (editing?.id ?? 'new') : null
  if (key !== initializedFor) {
    setInitializedFor(key)
    if (key) {
      setName(editing?.name ?? '')
      setDescription(editing?.description ?? '')
      setColor(editing?.color ?? 'emerald')
      setErrors({})
    }
  }

  const save = useMutation({
    mutationFn: (payload: { name: string; description?: string; color?: string }) =>
      editing ? vouchersApi.updateSegment(editing.id, payload) : vouchersApi.createSegment(payload),
    onSuccess: () => {
      toast.success(editing ? 'Đã cập nhật phân khúc' : 'Đã tạo phân khúc')
      onSaved()
    },
    onError: (error) => toast.error('Không lưu được phân khúc', errorMessage(error)),
  })

  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    const trimmed = name.trim()
    if (trimmed.length < 2) {
      setErrors({ name: 'Tên phân khúc tối thiểu 2 ký tự' })
      return
    }
    setErrors({})
    save.mutate({
      name: trimmed,
      description: description.trim() || undefined,
      color,
    })
  }

  return (
    <Dialog
      open={open}
      onClose={onClose}
      title={editing ? `Sửa phân khúc ${editing.name}` : 'Thêm phân khúc'}
    >
      <form onSubmit={onSubmit} className="space-y-3.5" noValidate>
        <Field label="Tên phân khúc" htmlFor="segment-name" error={errors.name} required>
          <Input
            id="segment-name"
            value={name}
            onChange={(event) => setName(event.target.value)}
            placeholder="Khách hàng quen"
            className="h-10 rounded-xl"
          />
        </Field>
        <Field label="Mô tả" htmlFor="segment-description" hint="Tối đa 500 ký tự">
          <Textarea
            id="segment-description"
            value={description}
            onChange={(event) => setDescription(event.target.value)}
            placeholder="Nhóm khách mua nhiều trong 90 ngày gần nhất"
            className="min-h-[72px] rounded-xl text-sm"
          />
        </Field>
        <Field label="Màu nhận diện" htmlFor="segment-color">
          <div className="flex flex-wrap gap-1.5" id="segment-color">
            {COLOR_OPTIONS.map((option) => (
              <button
                key={option}
                type="button"
                onClick={() => setColor(option)}
                aria-pressed={color === option}
                className={`cursor-pointer rounded-full border px-2.5 py-1 text-[11px] font-semibold transition-colors ${
                  color === option
                    ? 'border-primary bg-primary/10 text-primary'
                    : 'text-muted-foreground hover:bg-muted'
                }`}
              >
                {option}
              </button>
            ))}
          </div>
        </Field>
        <div className="flex justify-end gap-2 border-t pt-3">
          <AdminButton variant="ghost" onClick={onClose} className="rounded-xl">
            Huỷ
          </AdminButton>
          <AdminButton type="submit" loading={save.isPending} className="rounded-xl px-4 font-semibold">
            Lưu
          </AdminButton>
        </div>
      </form>
    </Dialog>
  )
}