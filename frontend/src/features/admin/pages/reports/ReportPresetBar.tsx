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
  /** Cấu hình đang áp dụng (dùng để lưu preset và xuất file). */
  applied: ReportQueryRequest | null
  dataset: ReportDatasetCatalog
  onApplyPreset: (request: ReportQueryRequest) => void
  onPrint: () => void
  onExport: (format: 'csv' | 'xlsx') => void
  exporting: 'csv' | 'xlsx' | null
  canExport: boolean
  hasUnappliedChanges?: boolean
}

/**
 * Thanh cấu hình đã lưu (localStorage) + xuất file (CSV/Excel/In PDF).
 * Đặt gọn gàng, không lấn át tác vụ đọc số liệu; mọi thao tác xuất đều bám sát cấu hình đã áp dụng.
 */
export function ReportPresetBar({
  applied,
  dataset,
  onApplyPreset,
  onPrint,
  onExport,
  exporting,
  canExport,
  hasUnappliedChanges,
}: ReportPresetBarProps) {
  const toast = useToast()
  const [presets, setPresets] = useState<ReportPreset[]>(() => loadPresets())
  const [selectedPresetId, setSelectedPresetId] = useState('')
  const [dialogOpen, setDialogOpen] = useState(false)
  const [name, setName] = useState('')

  useEffect(() => {
    setPresets(loadPresets())
  }, [])

  const selectedPreset = presets.find((p) => p.id === selectedPresetId)
  const deletablePreset =
    selectedPreset ?? presets.find((preset) => preset.request.dataset === dataset.key)

  const handleSave = () => {
    const trimmed = name.trim()
    if (!trimmed || !applied) {
      return
    }
    const next = savePreset(trimmed, applied)
    setPresets(next)
    setName('')
    setDialogOpen(false)
    toast.success(`Đã lưu cấu hình “${trimmed}”`)
  }

  const handleDelete = (preset: ReportPreset) => {
    setPresets(deletePreset(preset.id))
    if (selectedPresetId === preset.id) {
      setSelectedPresetId('')
    }
    toast.success(`Đã xoá cấu hình “${preset.name}”`)
  }

  return (
    <div
      className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-border bg-card px-3 py-2.5"
      data-print-hide="true"
    >
      <div className="flex flex-wrap items-center gap-2">
        <Select
          wrapperClassName="w-52 sm:w-60"
          value={selectedPresetId}
          aria-label="Cấu hình đã lưu"
          onChange={(event) => {
            const id = event.target.value
            setSelectedPresetId(id)
            const preset = presets.find((item) => item.id === id)
            if (preset) {
              onApplyPreset(preset.request)
            }
          }}
        >
          <option value="">— Cấu hình đã lưu ({presets.length}) —</option>
          {presets.map((preset) => (
            <option key={preset.id} value={preset.id}>
              {preset.name}
            </option>
          ))}
        </Select>

        {deletablePreset && (
          <AdminButton
            type="button"
            variant="ghost"
            size="icon"
            className="text-destructive"
            aria-label={`Xoá cấu hình ${deletablePreset.name}`}
            title={`Xoá cấu hình “${deletablePreset.name}”`}
            onClick={() => handleDelete(deletablePreset)}
          >
            <Trash2 className="h-4 w-4" />
          </AdminButton>
        )}

        <AdminButton
          type="button"
          variant="outline"
          size="sm"
          disabled={!applied}
          onClick={() => setDialogOpen(true)}
        >
          <Save className="h-3.5 w-3.5" aria-hidden="true" />
          Lưu cấu hình
        </AdminButton>
      </div>

      <div className="flex flex-wrap items-center gap-2">
        {hasUnappliedChanges && (
          <span className="text-xs text-muted-foreground hidden sm:inline">
            Xuất theo cấu hình đang áp dụng
          </span>
        )}
        <AdminButton
          type="button"
          variant="outline"
          size="sm"
          disabled={!canExport}
          loading={exporting === 'csv'}
          onClick={() => onExport('csv')}
        >
          <Download className="h-3.5 w-3.5" aria-hidden="true" />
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
          <Download className="h-3.5 w-3.5" aria-hidden="true" />
          Excel
        </AdminButton>
        <AdminButton
          type="button"
          variant="outline"
          size="sm"
          disabled={!canExport}
          onClick={onPrint}
        >
          <Printer className="h-3.5 w-3.5" aria-hidden="true" />
          In / PDF
        </AdminButton>
      </div>

      <Dialog
        open={dialogOpen}
        onClose={() => setDialogOpen(false)}
        title="Lưu cấu hình báo cáo"
        description="Lưu cấu hình đang áp dụng vào trình duyệt (localStorage, không gửi lên server)."
        footer={
          <>
            <AdminButton type="button" variant="ghost" onClick={() => setDialogOpen(false)}>
              Huỷ
            </AdminButton>
            <AdminButton type="button" disabled={!name.trim() || !applied} onClick={handleSave}>
              Lưu
            </AdminButton>
          </>
        }
      >
        <Input
          autoFocus
          placeholder="Ví dụ: Doanh thu theo tháng 2026"
          value={name}
          aria-label="Tên cấu hình báo cáo"
          onChange={(event) => setName(event.target.value)}
        />
      </Dialog>
    </div>
  )
}
