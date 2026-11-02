import { Info } from 'lucide-react'
import type { ReportDatasetCatalog, ReportGranularity, ReportQueryRequest } from '@/types/report.ts'
import { DATE_PRESETS, GRANULARITY_LABELS } from '@/types/report.ts'
import { AdminButton } from '@/features/admin/ui/AdminButton.tsx'
import { Field } from '@/features/shared/ui/Field.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { Select } from '@/features/shared/ui/Select.tsx'

/** Khớp giới hạn backend: tối đa 6 chiều, 8 chỉ số. */
export const MAX_DIMENSIONS = 6
export const MAX_METRICS = 8

export interface ReportBuilderPanelProps {
  datasets: ReportDatasetCatalog[]
  dataset: ReportDatasetCatalog
  request: ReportQueryRequest
  onDatasetChange: (key: string) => void
  onChange: (next: ReportQueryRequest) => void
  onRun: () => void
  isRunning: boolean
}

function toggle(values: string[], value: string): string[] {
  return values.includes(value) ? values.filter((item) => item !== value) : [...values, value]
}

/**
 * Bảng chọn chiều/chỉ số dựng bằng checkbox thuần vì dự án không dùng Radix; multi-select
 * `<select multiple>` khó dùng bằng chuột và không thân thiện với bàn phím/mobile.
 */
function OptionChecks({
  options,
  selected,
  onToggle,
  max,
  emptyLabel,
}: {
  options: { key: string; label: string }[]
  selected: string[]
  onToggle: (key: string) => void
  max: number
  emptyLabel: string
}) {
  if (options.length === 0) {
    return <p className="text-sm text-muted-foreground">{emptyLabel}</p>
  }
  return (
    <div className="space-y-1.5">
      {options.map((option) => {
        const checked = selected.includes(option.key)
        const disabled = !checked && selected.length >= max
        return (
          <label
            key={option.key}
            className={`flex items-center gap-2 rounded-md border border-border px-2.5 py-1.5 text-sm ${
              disabled ? 'opacity-50' : 'cursor-pointer hover:bg-muted/60'
            }`}
          >
            <input
              type="checkbox"
              className="h-4 w-4 accent-primary"
              checked={checked}
              disabled={disabled}
              onChange={() => onToggle(option.key)}
            />
            <span className="min-w-0 truncate">{option.label}</span>
          </label>
        )
      })}
      <p className="text-xs text-muted-foreground">
        Đã chọn {selected.length}/{max}
      </p>
    </div>
  )
}

export function ReportBuilderPanel({
  datasets,
  dataset,
  request,
  onDatasetChange,
  onChange,
  onRun,
  isRunning,
}: ReportBuilderPanelProps) {
  const activePreset = DATE_PRESETS.find(
    (preset) => preset.from() === request.from && preset.to() === request.to,
  )

  return (
    <form
      className="space-y-4 rounded-xl border border-border bg-card p-4"
      // Ẩn khối chọn cấu hình khi in; bảng số liệu mới là thứ admin cần trên giấy.
      data-print-hide="true"
      onSubmit={(event) => {
        event.preventDefault()
        onRun()
      }}
    >
      <div className="grid gap-3 lg:grid-cols-2">
        <Field label="Loại báo cáo" htmlFor="report-dataset" tooltip={dataset.grainNote ?? undefined}>
          <Select
            id="report-dataset"
            value={request.dataset}
            onChange={(event) => onDatasetChange(event.target.value)}
          >
            {datasets.map((item) => (
              <option key={item.key} value={item.key}>
                {item.label}
              </option>
            ))}
          </Select>
        </Field>

        <Field label="Cách gom nhóm theo thời gian" htmlFor="report-granularity">
          <Select
            id="report-granularity"
            value={request.granularity}
            onChange={(event) =>
              onChange({ ...request, granularity: event.target.value as ReportGranularity })
            }
          >
            {(Object.keys(GRANULARITY_LABELS) as ReportGranularity[]).map((value) => (
              <option key={value} value={value}>
                {GRANULARITY_LABELS[value]}
              </option>
            ))}
          </Select>
        </Field>
      </div>

      <div className="space-y-2">
        <span className="text-sm font-medium text-foreground">Khoảng thời gian</span>
        <div className="flex flex-wrap items-center gap-2">
          <div className="w-44">
            <Input
              type="date"
              value={request.from}
              max={request.to || undefined}
              aria-label="Từ ngày"
              onChange={(event) => onChange({ ...request, from: event.target.value })}
            />
          </div>
          <span className="text-sm text-muted-foreground">đến</span>
          <div className="w-44">
            <Input
              type="date"
              value={request.to}
              min={request.from || undefined}
              aria-label="Đến ngày"
              onChange={(event) => onChange({ ...request, to: event.target.value })}
            />
          </div>
        </div>
        <div className="flex flex-wrap gap-1.5">
          {DATE_PRESETS.map((preset) => (
            <AdminButton
              key={preset.label}
              type="button"
              variant={activePreset?.label === preset.label ? 'default' : 'outline'}
              size="sm"
              onClick={() =>
                onChange({ ...request, from: preset.from(), to: preset.to() })
              }
            >
              {preset.label}
            </AdminButton>
          ))}
        </div>
        <p className="text-xs text-muted-foreground">
          Khoảng ngày luôn bao gồm cả ngày bắt đầu và ngày kết thúc.
        </p>
      </div>

      <div className="grid gap-4 lg:grid-cols-2">
        <Field
          label="Chiều (nhóm theo)"
          hint="Chọn tối đa 6 chiều; thứ tự chọn quyết định thứ tự cột."
        >
          <OptionChecks
            options={dataset.dimensions}
            selected={request.dimensions}
            max={MAX_DIMENSIONS}
            emptyLabel="Dataset này không có chiều nào."
            onToggle={(key) => onChange({ ...request, dimensions: toggle(request.dimensions, key) })}
          />
        </Field>

        <Field
          label="Chỉ số đo"
          required
          hint={`Chọn 1-${MAX_METRICS} chỉ số.`}
          error={request.metrics.length === 0 ? 'Cần ít nhất một chỉ số để chạy báo cáo.' : undefined}
        >
          <OptionChecks
            options={dataset.metrics}
            selected={request.metrics}
            max={MAX_METRICS}
            emptyLabel="Dataset này không có chỉ số nào."
            onToggle={(key) => onChange({ ...request, metrics: toggle(request.metrics, key) })}
          />
        </Field>
      </div>

      <label className="flex items-center gap-2 text-sm">
        <input
          type="checkbox"
          className="h-4 w-4 accent-primary"
          checked={request.compare === true}
          onChange={(event) => onChange({ ...request, compare: event.target.checked })}
        />
        So sánh với khoảng liền trước cùng độ dài
      </label>

      <div className="flex flex-wrap items-center gap-2">
        <AdminButton type="submit" loading={isRunning} disabled={request.metrics.length === 0}>
          Xem báo cáo
        </AdminButton>
        {dataset.description && (
          <span className="flex items-start gap-1.5 text-xs text-muted-foreground">
            <Info className="mt-0.5 h-3.5 w-3.5 shrink-0" />
            {dataset.description}
          </span>
        )}
      </div>
    </form>
  )
}