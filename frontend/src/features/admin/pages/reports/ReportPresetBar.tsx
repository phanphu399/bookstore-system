import { useEffect, useState } from 'react'
import { Download, Printer, Save, Trash2 } from 'lucide-react'
import type { ReportDatasetCatalog, ReportQueryRequest } from '@/types/report.ts'
import type { ReportPreset } from './report-presets.ts'
import { deletePreset, loadPresets, savePreset } from './report-presets.ts'
import { AdminButton } from '@/features/admin/ui/AdminButton.tsx'
import { Dialog } from '@/features/shared/ui/Dialog.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { Select } from '@/features/shared/ui/Select.tsx'
import { useToast } from '@/app/hooks/useToast.ts'

export interface ReportPresetBarProps {
  request: ReportQueryRequest
  dataset: ReportDatasetCatalog
  onApply: (request: ReportQueryRequest) => void
  onPrint: () => void
  onExport: (format: 'csv' | 'xlsx') => void
  exporting: 'csv' | 'xlsx' | null
  canExport: boolean
}

/**
 * Thanh preset + xuất file.
 *
 * Preset lưu trong `localStorage` của chính trình duyệt nên danh sách được đọc lại sau mỗi
 * lần thêm/xoá thay vì đồng bộ qua react-query.
 */
export function ReportPresetBar({
  request,
  dataset,
  onApply,
  onPrint,
  onExport,
  exporting,
  canExport,
}: ReportPresetBarProps) {
  const toast = useToast()
  const [presets, setPresets] = useState<ReportPreset[]>(() => loadPresets())
  const [dialogOpen, setDialogOpen] = useState(false)
  const [name, setName] = useState('')

  useEffect(() => {
    setPresets(loadPresets())
  }, [])

  const handleSave = () => {
    const trimmed = name.trim()
    if (!trimmed) {
      return
    }
    const next = savePreset(trimmed, request)
    setPresets(next)
    setName('')
    setDialogOpen(false)
    toast.success(`Đã lưu báo cáo “${trimmed}”`)
  }

  const handleDelete = (preset: ReportPreset) => {
    setPresets(deletePreset(preset.id))
    toast.success(`Đã xoá báo cáo “${preset.name}”`)
  }

  return (
    <div
      className="flex flex-wrap items-center gap-2 rounded-xl border border-border bg-card p-3"
      data-print-hide="true"
    >
      <Select
        wrapperClassName="w-56"
        value=""
        aria-label="Báo cáo đã lưu"
        onChange={(event) => {
          const preset = presets.find((item) => item.id === event.target.value)
          if (preset) {
            onApply(preset.request)
          }
        }}
      >
        <option value="">— Chọn báo cáo đã lưu —</option>
        {presets.map((preset) => (
          <option key={preset.id} value={preset.id}>
            {preset.name}
          </option>
        ))}
      </Select>

      {presets
        .filter((preset) => preset.request.dataset === dataset.key)
        .slice(0, 1)
        .map((preset) => (
          <AdminButton
            key={preset.id}
            type="button"
            variant="ghost"
            size="icon"
            className="text-destructive"
            aria-label={`Xoá báo cáo ${preset.name}`}
            onClick={() => handleDelete(preset)}
          >
            <Trash2 className="h-4 w-4" />
          </AdminButton>
        ))}

      <AdminButton type="button" variant="outline" size="sm" onClick={() => setDialogOpen(true)}>
        <Save className="h-4 w-4" />
        Lưu cấu hình
      </AdminButton>

      <div className="ml-auto flex flex-wrap items-center gap-2">
        <AdminButton
          type="button"
          variant="outline"
          size="sm"
          disabled={!canExport}
          loading={exporting === 'csv'}
          onClick={() => onExport('csv')}
        >
          <Download className="h-4 w-4" />
          CSV
        </AdminButton>
        <AdminButton
          type="button"
          variant="outline"
          size="sm"
          disabled={!canExport}
          loading={exporting === 'xlsx'}
          onClick={() => onExport('xlsx')}
        >
          <Download className="h-4 w-4" />
          Excel
        </AdminButton>
        <AdminButton type="button" variant="outline" size="sm" disabled={!canExport} onClick={onPrint}>
          <Printer className="h-4 w-4" />
          In / PDF
        </AdminButton>
      </div>

      <Dialog
        open={dialogOpen}
        onClose={() => setDialogOpen(false)}
        title="Lưu cấu hình báo cáo"
        description="Cấu hình được lưu trên máy này (không gửi lên server)."
        footer={
          <>
            <AdminButton type="button" variant="ghost" onClick={() => setDialogOpen(false)}>
              Huỷ
            </AdminButton>
            <AdminButton type="button" disabled={!name.trim()} onClick={handleSave}>
              Lưu
            </AdminButton>
          </>
        }
      >
        <Input
          autoFocus
          placeholder="Ví dụ: Doanh thu theo tháng 2026"
          value={name}
          aria-label="Tên báo cáo"
          onChange={(event) => setName(event.target.value)}
        />
      </Dialog>
    </div>
  )
}