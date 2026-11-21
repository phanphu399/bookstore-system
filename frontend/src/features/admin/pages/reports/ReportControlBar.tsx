import { useState } from 'react'
import { Calendar, GitCompareArrows, Play } from 'lucide-react'
import type { ReportDatasetCatalog, ReportQueryRequest } from '@/types/report.ts'
import { AdminButton } from '@/features/admin/ui/AdminButton.tsx'
import { Badge } from '@/features/shared/ui/Badge.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { Select } from '@/features/shared/ui/Select.tsx'
import { cn } from '@/lib/utils.ts'
import {
  ALL_DATE_PRESETS,
  detectActivePreset,
  diffDaysInclusive,
  formatDateVi,
  PRIMARY_DATE_PRESETS,
  SECONDARY_DATE_PRESETS,
  validateDateRange,
} from './report-dates.ts'

export interface ReportControlBarProps {
  datasets: ReportDatasetCatalog[]
  draft: ReportQueryRequest
  applied: ReportQueryRequest | null
  hasUnappliedChanges: boolean
  isFetching: boolean
  onDatasetChange: (key: string) => void
  onChangeDraft: (next: ReportQueryRequest) => void
  onApply: () => void
}

/**
 * Thanh điều khiển chính đặt ngay đầu trang: loại báo cáo, khoảng ngày, so sánh kỳ trước
 * và nút Áp dụng cấu hình. Mọi chỉnh sửa chỉ cập nhật `draft`, không làm mất kết quả đang xem.
 */
export function ReportControlBar({
  datasets,
  draft,
  applied,
  hasUnappliedChanges,
  isFetching,
  onDatasetChange,
  onChangeDraft,
  onApply,
}: ReportControlBarProps) {
  const activePresetId = detectActivePreset(draft.from, draft.to)
  const [customExpanded, setCustomExpanded] = useState(false)
  const showDateInputs = customExpanded || activePresetId === 'custom'

  const dateValidation = validateDateRange(draft.from, draft.to)
  const canApply = dateValidation.valid && draft.metrics.length > 0

  const appliedDays = applied ? diffDaysInclusive(applied.from, applied.to) : 0

  const applyPresetRange = (presetId: string) => {
    const preset = ALL_DATE_PRESETS.find((item) => item.id === presetId)
    if (!preset) {
      return
    }
    const { from, to } = preset.getRange()
    setCustomExpanded(false)
    onChangeDraft({ ...draft, from, to })
  }

  return (
    <section
      aria-label="Điều khiển báo cáo chính"
      className="rounded-xl border border-border bg-card p-4 space-y-3"
      data-print-hide="true"
    >
      <div className="flex flex-col gap-3 lg:flex-row lg:items-end lg:justify-between">
        <div className="grid flex-1 gap-3 sm:grid-cols-2 lg:flex lg:flex-wrap lg:items-end">
          <div className="min-w-[210px] sm:max-w-xs space-y-1">
            <label htmlFor="report-main-dataset" className="block text-xs font-medium text-muted-foreground">
              Loại báo cáo
            </label>
            <Select
              id="report-main-dataset"
              value={draft.dataset}
              onChange={(event) => onDatasetChange(event.target.value)}
            >
              {datasets.map((item) => (
                <option key={item.key} value={item.key}>
                  {item.label}
                </option>
              ))}
            </Select>
          </div>

          <div className="space-y-1">
            <span className="block text-xs font-medium text-muted-foreground">
              Khoảng thời gian (giờ Việt Nam)
            </span>
            <div className="flex flex-wrap items-center gap-1.5">
              {PRIMARY_DATE_PRESETS.map((preset) => {
                const isActive = activePresetId === preset.id && !customExpanded
                return (
                  <AdminButton
                    key={preset.id}
                    type="button"
                    size="sm"
                    variant={isActive ? 'default' : 'outline'}
                    onClick={() => applyPresetRange(preset.id)}
                  >
                    {preset.label}
                  </AdminButton>
                )
              })}

              <Select
                wrapperClassName="w-36"
                aria-label="Khoảng thời gian dài hơn"
                value={
                  SECONDARY_DATE_PRESETS.some((p) => p.id === activePresetId)
                    ? activePresetId
                    : ''
                }
                onChange={(event) => {
                  if (event.target.value) {
                    applyPresetRange(event.target.value)
                  }
                }}
              >
                <option value="">Thêm khoảng…</option>
                {SECONDARY_DATE_PRESETS.map((preset) => (
                  <option key={preset.id} value={preset.id}>
                    {preset.label}
                  </option>
                ))}
              </Select>

              <AdminButton
                type="button"
                size="sm"
                variant={showDateInputs ? 'secondary' : 'outline'}
                onClick={() => setCustomExpanded((prev) => !prev)}
                aria-expanded={showDateInputs}
              >
                <Calendar className="h-3.5 w-3.5" aria-hidden="true" />
                Tùy chỉnh
              </AdminButton>
            </div>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-3 pt-1 lg:pt-0">
          <label className="inline-flex cursor-pointer items-center gap-2 rounded-lg border border-border bg-muted/30 px-3 py-1.5 text-sm select-none hover:bg-muted/50">
            <input
              type="checkbox"
              className="h-4 w-4 accent-primary"
              checked={draft.compare === true}
              onChange={(event) =>
                onChangeDraft({ ...draft, compare: event.target.checked })
              }
            />
            <GitCompareArrows className="h-4 w-4 text-muted-foreground" aria-hidden="true" />
            <span>So sánh kỳ trước</span>
          </label>

          <AdminButton
            type="button"
            onClick={onApply}
            disabled={!canApply}
            loading={isFetching}
          >
            <Play className="h-3.5 w-3.5" aria-hidden="true" />
            Áp dụng
          </AdminButton>
        </div>
      </div>

      {showDateInputs && (
        <div className="rounded-lg border border-border bg-muted/20 p-3 space-y-2">
          <div className="flex flex-wrap items-start gap-3">
            <div className="space-y-1">
              <label htmlFor="report-from-date" className="block text-xs font-medium text-foreground">
                Từ ngày <span className="text-muted-foreground font-normal">(YYYY-MM-DD hoặc chọn lịch)</span>
              </label>
              <Input
                id="report-from-date"
                type="date"
                value={draft.from}
                max={draft.to || undefined}
                aria-invalid={Boolean(dateValidation.fromError || dateValidation.rangeError)}
                className={cn(
                  'w-44',
                  (dateValidation.fromError || dateValidation.rangeError) && 'border-destructive',
                )}
                onChange={(event) => onChangeDraft({ ...draft, from: event.target.value })}
              />
              {dateValidation.fromError && (
                <p className="text-xs font-medium text-destructive" role="alert">
                  {dateValidation.fromError}
                </p>
              )}
            </div>

            <div className="space-y-1">
              <label htmlFor="report-to-date" className="block text-xs font-medium text-foreground">
                Đến ngày <span className="text-muted-foreground font-normal">(bao gồm cả ngày cuối)</span>
              </label>
              <Input
                id="report-to-date"
                type="date"
                value={draft.to}
                min={draft.from || undefined}
                aria-invalid={Boolean(dateValidation.toError || dateValidation.rangeError)}
                className={cn(
                  'w-44',
                  (dateValidation.toError || dateValidation.rangeError) && 'border-destructive',
                )}
                onChange={(event) => onChangeDraft({ ...draft, to: event.target.value })}
              />
              {dateValidation.toError && (
                <p className="text-xs font-medium text-destructive" role="alert">
                  {dateValidation.toError}
                </p>
              )}
            </div>
          </div>

          {dateValidation.rangeError && !dateValidation.fromError && (
            <p className="text-xs font-medium text-destructive" role="alert">
              {dateValidation.rangeError}
            </p>
          )}
        </div>
      )}

      {!showDateInputs && !dateValidation.valid && (
        <p className="text-xs font-medium text-destructive" role="alert">
          {dateValidation.fromError ?? dateValidation.toError ?? dateValidation.rangeError}
        </p>
      )}

      <div className="flex flex-wrap items-center justify-between gap-2 border-t border-border/60 pt-2.5 text-xs text-muted-foreground">
        <div className="flex flex-wrap items-center gap-2">
          {applied ? (
            <span>
              Đang áp dụng:{' '}
              <strong className="font-medium text-foreground">
                {formatDateVi(applied.from)} – {formatDateVi(applied.to)}
              </strong>{' '}
              ({appliedDays} ngày, tính cả ngày đầu &amp; cuối)
            </span>
          ) : (
            <span>Chưa chạy báo cáo nào.</span>
          )}
        </div>

        {hasUnappliedChanges && (
          <Badge variant="warning" role="status">
            Có thay đổi chưa áp dụng — bấm “Áp dụng” để cập nhật số liệu
          </Badge>
        )}
      </div>
    </section>
  )
}
