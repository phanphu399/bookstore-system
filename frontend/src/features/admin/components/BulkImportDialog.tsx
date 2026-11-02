import { useEffect, useRef, useState } from 'react'
import { AlertTriangle, CheckCircle2, Download, FileUp, Loader2 } from 'lucide-react'
import { catalogImportApi } from '@/api/catalog-import.ts'
import { errorMessage } from '@/api/client.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { Dialog } from '@/features/shared/ui/Dialog.tsx'
import { Button } from '@/features/shared/ui/Button.tsx'
import { downloadCsv } from '@/lib/csv.ts'
import type { ImportColumnSpec, ImportResource, ImportResultResponse } from '@/types/catalog.ts'

interface BulkImportDialogProps {
  open: boolean
  onClose: () => void
  resource: ImportResource
  displayName: string
  columns: ImportColumnSpec[]
  /** Gọi sau khi nhập có ít nhất một dòng mới, để trang làm mới danh sách. */
  onImported: () => void
}

const ACCEPT = '.csv,.xlsx,.xls,.json'

/**
 * Hộp thoại nhập danh mục từ file, dùng chung cho cả bốn loại (sách, tác giả,
 * NXB, danh mục) vì phần đọc file và phần báo lỗi giống hệt nhau.
 *
 * <p>Nguyên tắc hiển thị: kết quả phải trả lời ngay "nhập được bao nhiêu, hỏng ở
 * dòng nào" chứ không chỉ báo thành công. Lỗi cấp dòng nằm trong bảng, lỗi cấp file
 * (sai định dạng, thiếu cột bắt buộc) làm toast đỏ kèm câu tiếng Việt của backend.
 */
export function BulkImportDialog({
  open,
  onClose,
  resource,
  displayName,
  columns,
  onImported,
}: BulkImportDialogProps) {
  const toast = useToast()
  const inputRef = useRef<HTMLInputElement>(null)
  const [file, setFile] = useState<File | null>(null)
  const [pending, setPending] = useState(false)
  const [result, setResult] = useState<ImportResultResponse | null>(null)

  // Đóng hộp thoại thì bỏ file đang chọn, tránh mở lại vẫn thấy tên file cũ.
  useEffect(() => {
    if (!open) {
      setFile(null)
      setResult(null)
      setPending(false)
    }
  }, [open])

  const reset = () => {
    setFile(null)
    setResult(null)
    if (inputRef.current) inputRef.current.value = ''
  }

  const submit = async () => {
    if (!file || pending) return
    setPending(true)
    try {
      const data = await catalogImportApi.upload(resource, file)
      setResult(data)
      if (data.imported > 0) {
        onImported()
        toast.success(
          `Đã nhập ${data.imported} ${displayName.toLowerCase()}`,
          data.skipped > 0 ? `${data.skipped} dòng bị bỏ qua, xem chi tiết bên dưới.` : undefined,
        )
      } else if (data.errors.length === 0) {
        // Không có dòng mới và cũng không có lỗi: toàn bộ dòng đều trùng dữ liệu sẵn có.
        toast.success(`Không có ${displayName.toLowerCase()} mới`, 'Mọi dòng trong file đã tồn tại.')
      }
    } catch (error) {
      toast.error(`Không nhập được ${displayName.toLowerCase()}`, errorMessage(error))
    } finally {
      setPending(false)
    }
  }

  const requiredLabels = columns.filter((c) => c.required).map((c) => c.label)

  return (
    <Dialog
      open={open}
      onClose={onClose}
      title={`Nhập ${displayName.toLowerCase()} từ file`}
      description="Nhập hàng loạt từ CSV, Excel hoặc JSON. Dòng hợp lệ vẫn được nhập dù có dòng sai."
      className="max-w-2xl"
      footer={
        <>
          <Button type="button" variant="ghost" onClick={onClose}>
            Đóng
          </Button>
          <Button type="button" onClick={submit} disabled={!file || pending}>
            {pending && <Loader2 className="h-4 w-4 animate-spin" />}
            {pending ? 'Đang nhập…' : 'Nhập'}
          </Button>
        </>
      }
    >
      <div className="space-y-4">
        <div className="rounded-lg border bg-muted/40 p-3 text-sm">
          <p className="text-muted-foreground">
            Cột bắt buộc: <span className="font-medium text-foreground">{requiredLabels.join(', ')}</span>
          </p>
          <p className="mt-1 text-muted-foreground">
            Tuỳ chọn: {columns.filter((c) => !c.required).map((c) => c.label).join(', ') || 'không có'}
          </p>
          <button
            type="button"
            onClick={() =>
              downloadCsv(
                `mau-${resource}.csv`,
                columns.map((c) => c.label),
                [columns.map((c) => c.sample ?? '')],
              )
            }
            className="mt-2 inline-flex items-center gap-1.5 text-sm font-medium text-primary hover:underline"
          >
            <Download className="h-3.5 w-3.5" /> Tải file mẫu
          </button>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <input
            ref={inputRef}
            type="file"
            accept={ACCEPT}
            className="hidden"
            onChange={(event) => {
              setFile(event.target.files?.[0] ?? null)
              setResult(null)
            }}
          />
          <Button
            type="button"
            variant="outline"
            onClick={() => inputRef.current?.click()}
            className="gap-1.5"
          >
            <FileUp className="h-4 w-4" /> Chọn file
          </Button>
          {file && (
            <span className="truncate text-sm text-muted-foreground">
              {file.name} · {(file.size / 1024).toFixed(1)} KB
            </span>
          )}
        </div>

        {result && (
          <div className="space-y-3">
            <div className="flex items-center gap-2 rounded-lg border border-emerald-500/40 bg-emerald-500/10 px-3 py-2.5 text-sm">
              <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" />
              <span>
                Đã nhập <strong>{result.imported}</strong> / {result.totalRows} dòng
                {result.skipped > 0 && <> · bỏ qua {result.skipped} dòng</>}
              </span>
            </div>

            {result.createdRelated.length > 0 && (
              <div className="rounded-lg border bg-muted/40 p-3 text-sm">
                <p className="font-medium">Đã tự tạo để gắn cho dòng nhập:</p>
                <ul className="mt-1 list-inside list-disc text-muted-foreground">
                  {result.createdRelated.map((note) => (
                    <li key={note}>{note}</li>
                  ))}
                </ul>
              </div>
            )}

            {result.errors.length > 0 && (
              <div className="rounded-lg border border-destructive/40">
                <p className="flex items-center gap-1.5 border-b px-3 py-2 text-sm font-medium text-destructive">
                  <AlertTriangle className="h-4 w-4" />
                  {result.errors.length} lỗi trong file — sửa đúng dòng rồi nhập lại
                </p>
                <div className="max-h-56 overflow-y-auto">
                  <table className="w-full text-sm">
                    <thead className="sticky top-0 bg-muted text-left">
                      <tr>
                        <th className="w-16 px-3 py-1.5 font-medium">Dòng</th>
                        <th className="w-32 px-3 py-1.5 font-medium">Cột</th>
                        <th className="px-3 py-1.5 font-medium">Lý do</th>
                      </tr>
                    </thead>
                    <tbody>
                      {result.errors.map((error, index) => (
                        <tr key={`${error.row}-${index}`} className="border-t">
                          <td className="px-3 py-1.5 tabular-nums">{error.row}</td>
                          <td className="px-3 py-1.5 text-muted-foreground">
                            {error.field ? columns.find((c) => c.key === error.field)?.label ?? error.field : '—'}
                          </td>
                          <td className="px-3 py-1.5">{error.message}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            )}

            <Button type="button" variant="ghost" size="sm" onClick={reset}>
              Chọn file khác
            </Button>
          </div>
        )}
      </div>
    </Dialog>
  )
}