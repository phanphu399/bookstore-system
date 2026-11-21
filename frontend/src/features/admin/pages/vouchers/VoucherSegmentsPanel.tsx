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
import { Skeleton } from '@/features/shared/ui/Skeleton.tsx'
import { Textarea } from '@/features/shared/ui/Textarea.tsx'
import { formatNumber } from '@/lib/format.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import type { SegmentSummary } from '@/types/voucher.ts'
import { SegmentColorDot } from './voucher-admin-ui.tsx'

/** Màu badge gợi ý — backend chỉ nhận tên chữ thường theo quy ước Tailwind. */
const COLOR_OPTIONS = ['emerald', 'blue', 'purple', 'amber', 'rose', 'slate'] as const

/**
 * Quản lý phân khúc khách hàng (customer_segments) phục vụ phân loại và báo cáo doanh thu theo nhóm khách.
 * Lưu ý (V68): Quy tắc phân khúc theo từng voucher đã được gỡ; phân khúc tự động (auto) được đồng bộ theo hạng thành viên.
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
    return (
      <div className="grid grid-cols-1 gap-3 md:grid-cols-2 xl:grid-cols-3" aria-busy="true" aria-label="Đang tải phân khúc">
        {Array.from({ length: 6 }).map((_, index) => (
          <div key={index} className="space-y-3 rounded-xl border bg-card p-4">
            <div className="flex items-start justify-between gap-2">
              <div className="space-y-1.5 flex-1">
                <Skeleton className="h-5 w-36" />
                <Skeleton className="h-3.5 w-48" />
              </div>
              <Skeleton className="h-5 w-20 rounded-full" />
            </div>
            <Skeleton className="h-4 w-28" />
          </div>
        ))}
      </div>
    )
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
            Phân loại khách hàng theo nhóm thủ công hoặc hạng thành viên tự động để phục vụ thống kê và báo cáo.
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
          description="Tạo phân khúc đầu tiên — ví dụ “Khách hàng quen” — để phân loại nhóm khách và theo dõi trong báo cáo."
        />
      ) : (
        <ul className="grid grid-cols-1 gap-3 md:grid-cols-2 xl:grid-cols-3">
          {items.map((segment) => {
            const isManual = segment.buildMode === 'manual'
            return (
              <li key={segment.id} className="flex flex-col gap-2.5 rounded-xl border bg-card p-4 shadow-2xs transition-colors hover:border-border">
                <div className="flex items-start justify-between gap-2">
                  <div className="min-w-0">
                    <div className="flex items-center gap-2">
                      <p className="truncate font-semibold">{segment.name}</p>
                      <Badge variant={isManual ? 'outline' : 'info'} className="text-[10px]">
                        {isManual ? 'Thủ công' : 'Tự động'}
                      </Badge>
                    </div>
                    {segment.description && (
                      <p className="mt-1 line-clamp-2 text-xs text-muted-foreground">{segment.description}</p>
                    )}
                  </div>
                  <SegmentColorDot color={segment.color} />
                </div>

                <div className="mt-auto flex items-center justify-between border-t border-border/50 pt-2.5 text-xs text-muted-foreground">
                  <span className="inline-flex items-center gap-1.5 tabular-nums font-medium text-foreground">
                    <Users className="h-3.5 w-3.5 text-muted-foreground" /> {formatNumber(segment.memberCount)} thành viên
                  </span>
                  <div className="flex gap-1">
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
                      disabled={!isManual}
                      title={!isManual
                        ? 'Phân khúc tự động do hệ thống đồng bộ — không thể xoá'
                        : 'Xoá phân khúc'}
                      className="h-7 px-2.5 text-destructive"
                      onClick={() => setPendingDelete(segment)}
                    >
                      Xoá
                    </AdminButton>
                  </div>
                </div>
              </li>
            )
          })}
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