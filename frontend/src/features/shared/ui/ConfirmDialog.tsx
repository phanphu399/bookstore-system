import type { ReactNode } from 'react'
import { Button } from '@/features/shared/ui/Button.tsx'
import { Dialog } from '@/features/shared/ui/Dialog.tsx'

export interface ConfirmDialogProps {
  open: boolean
  title: string
  description?: string
  confirmLabel?: string
  cancelLabel?: string
  destructive?: boolean
  loading?: boolean
  /** Nội dung phụ hiện giữa mô tả và hàng nút, ví dụ lựa chọn hành động khác. */
  children?: ReactNode
  onConfirm: () => void
  onClose: () => void
}

/** Hộp thoại xác nhận cho hành động nguy hiểm (xoá, huỷ…). */
export function ConfirmDialog({
  open,
  title,
  description,
  confirmLabel = 'Xác nhận',
  cancelLabel = 'Huỷ',
  destructive,
  loading,
  children,
  onConfirm,
  onClose,
}: ConfirmDialogProps) {
  return (
    <Dialog
      open={open}
      onClose={onClose}
      title={title}
      description={description}
      footer={
        <>
          <Button variant="outline" onClick={onClose} disabled={loading}>
            {cancelLabel}
          </Button>
          <Button
            variant={destructive ? 'destructive' : 'default'}
            onClick={onConfirm}
            loading={loading}
          >
            {confirmLabel}
          </Button>
        </>
      }
    >
      {children}
    </Dialog>
  )
}
