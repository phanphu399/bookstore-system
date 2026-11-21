import { Info } from 'lucide-react'
import type { ReportDatasetCatalog, ReportGranularity, ReportQueryRequest } from '@/types/report.ts'
import { GRANULARITY_LABELS } from '@/types/report.ts'
import { AdminButton } from '@/features/admin/ui/AdminButton.tsx'
import { Field } from '@/features/shared/ui/Field.tsx'
import { Select } from '@/features/shared/ui/Select.tsx'

/** Khớp giới hạn backend: tối đa 6 chiều, 8 chỉ số. */
export const MAX_DIMENSIONS = 6
export const MAX_METRICS = 8

export interface ReportBuilderPanelProps {
  dataset: ReportDatasetCatalog
  request: ReportQueryRequest
  onChange: (next: ReportQueryRequest) => void
  onRun: () => void
  isRunning: boolean
  canRun: boolean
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
      <div className="grid gap-1.5 sm:grid-cols-2">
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
              <span className="min-w-0 truncate" title={option.label}>
                {option.label}
              </span>
            </label>
          )
        })}
      </div>
      <p className="text-xs text-muted-foreground">
        Đã chọn {selected.length}/{max}
      </p>
    </div>
  )
}

export function ReportBuilderPanel({
  dataset,
  request,
  onChange,
  onRun,
  isRunning,
  canRun,
}: ReportBuilderPanelProps) {
  return (
    <form
      className="space-y-4"
      data-print-hide="true"
      onSubmit={(event) => {
        event.preventDefault()
        onRun()
      }}
    >
      <div className="grid gap-3 lg:grid-cols-2">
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

        {dataset.description && (
          <div className="flex items-start gap-2 rounded-lg border border-border bg-muted/30 p-3 text-xs text-muted-foreground">
            <Info className="mt-0.5 h-4 w-4 shrink-0 text-info" aria-hidden="true" />
            <div className="space-y-1">
              <p>{dataset.description}</p>
              {dataset.grainNote && <p className="text-foreground/80">{dataset.grainNote}</p>}
            </div>
          </div>
        )}
      </div>

      <div className="grid gap-4 lg:grid-cols-2">
        <Field
          label="Chiều (nhóm theo trong bảng)"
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

      <div className="flex flex-wrap items-center gap-2 pt-1">
        <AdminButton type="submit" loading={isRunning} disabled={!canRun}>
          Áp dụng cấu hình
        </AdminButton>
      </div>
    </form>
  )
}
