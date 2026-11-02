import { Plus, Trash2 } from 'lucide-react'
import type {
  ReportDatasetCatalog,
  ReportFilter,
  ReportFilterGroup,
  ReportOption,
} from '@/types/report.ts'
import { allowedOperators, OPERATOR_LABELS, operatorSpec } from '@/types/report.ts'
import { AdminButton } from '@/features/admin/ui/AdminButton.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { Select } from '@/features/shared/ui/Select.tsx'
import { cn } from '@/lib/utils.ts'

/** Giới hạn khớp `ReportQueryRequest` của backend để báo lỗi ngay tại UI. */
export const MAX_FILTER_GROUPS = 6
export const MAX_FILTERS_PER_GROUP = 5

export interface ReportFilterEditorProps {
  dataset: ReportDatasetCatalog
  groups: ReportFilterGroup[]
  onChange: (groups: ReportFilterGroup[]) => void
  error?: string
}

function emptyFilter(options: ReportOption[]): ReportFilter {
  const first = options[0]
  return {
    field: first?.key ?? '',
    operator: first ? allowedOperators(first.type)[0].value : 'EQ',
    values: [],
  }
}

function describeValues(values: string[]): string {
  return values.filter(Boolean).join(', ')
}

/**
 * Trình soạn bộ lọc nhiều nhóm: mỗi nhóm nối các điều kiện bằng AND/OR, các nhóm luôn
 * nối với nhau bằng AND.
 *
 * Giao diện này khớp 1-1 với `filterGroups` mà backend nhận, nên không cần chuyển đổi
 * cấu trúc khi chạy báo cáo.
 */
export function ReportFilterEditor({ dataset, groups, onChange, error }: ReportFilterEditorProps) {
  const addGroup = () => {
    if (groups.length >= MAX_FILTER_GROUPS) {
      return
    }
    onChange([...groups, { operator: 'AND', filters: [emptyFilter(dataset.filters)] }])
  }

  const updateGroup = (index: number, group: ReportFilterGroup) => {
    const next = [...groups]
    next[index] = group
    onChange(next)
  }

  const removeGroup = (index: number) => {
    onChange(groups.filter((_, position) => position !== index))
  }

  const addFilter = (groupIndex: number) => {
    const group = groups[groupIndex]
    if (group.filters.length >= MAX_FILTERS_PER_GROUP) {
      return
    }
    updateGroup(groupIndex, {
      ...group,
      filters: [...group.filters, emptyFilter(dataset.filters)],
    })
  }

  const updateFilter = (groupIndex: number, filterIndex: number, filter: ReportFilter) => {
    const group = groups[groupIndex]
    const filters = [...group.filters]
    filters[filterIndex] = filter
    updateGroup(groupIndex, { ...group, filters })
  }

  const removeFilter = (groupIndex: number, filterIndex: number) => {
    const group = groups[groupIndex]
    const filters = group.filters.filter((_, position) => position !== filterIndex)
    if (filters.length === 0) {
      // Nhóm không còn điều kiện nào thì bỏ hẳn nhóm để không gửi nhóm rỗng lên server.
      removeGroup(groupIndex)
      return
    }
    updateGroup(groupIndex, { ...group, filters })
  }

  const changeField = (groupIndex: number, filterIndex: number, field: string) => {
    const option = dataset.filters.find((item) => item.key === field)
    const current = groups[groupIndex].filters[filterIndex]
    const operators = option ? allowedOperators(option.type) : []
    const operator = operators.some((spec) => spec.value === current.operator)
      ? current.operator
      : (operators[0]?.value ?? 'EQ')
    // Giá trị cũ có thể không còn hợp lệ với kiểu trường mới nên reset cho an toàn.
    updateFilter(groupIndex, filterIndex, { field, operator, values: [] })
  }

  return (
    <div className="space-y-3">
      {groups.length === 0 && (
        <p className="text-sm text-muted-foreground">
          Chưa có điều kiện nào. Thêm nhóm khi muốn lọc, ví dụ “Trạng thái là Đã hủy” và
          “Tỉnh/Thành là Hà Nội”.
        </p>
      )}

      {groups.map((group, groupIndex) => (
        <div key={groupIndex} className="rounded-lg border border-border bg-muted/30 p-3">
          <div className="mb-2 flex flex-wrap items-center gap-2">
            <span className="text-xs font-medium text-muted-foreground">Nhóm {groupIndex + 1}</span>
            <Select
              wrapperClassName="w-44"
              value={group.operator}
              aria-label={`Toán tử giữa các điều kiện của nhóm ${groupIndex + 1}`}
              onChange={(event) =>
                updateGroup(groupIndex, {
                  ...group,
                  operator: event.target.value === 'OR' ? 'OR' : 'AND',
                })
              }
            >
              <option value="AND">khớp tất cả (AND)</option>
              <option value="OR">khớp một trong các (OR)</option>
            </Select>
            <span className="text-xs text-muted-foreground">
              Các nhóm luôn nối với nhau bằng AND
            </span>
            <AdminButton
              type="button"
              variant="ghost"
              size="sm"
              className="ml-auto text-destructive"
              onClick={() => removeGroup(groupIndex)}
            >
              <Trash2 className="h-4 w-4" />
              Xoá nhóm
            </AdminButton>
          </div>

          <div className="space-y-2">
            {group.filters.map((filter, filterIndex) => {
              const option = dataset.filters.find((item) => item.key === filter.field)
              const spec = operatorSpec(filter.operator)
              const operators = option ? allowedOperators(option.type) : []
              return (
                <div
                  key={filterIndex}
                  className={cn(
                    'grid gap-2',
                    spec.values === 2
                      ? 'sm:grid-cols-[1fr_1fr_1fr_auto]'
                      : 'sm:grid-cols-[1fr_1fr_1fr_auto]',
                  )}
                >
                  <Select
                    wrapperClassName="w-full"
                    value={filter.field}
                    aria-label="Trường lọc"
                    onChange={(event) =>
                      changeField(groupIndex, filterIndex, event.target.value)
                    }
                  >
                    {dataset.filters.map((item) => (
                      <option key={item.key} value={item.key}>
                        {item.label}
                      </option>
                    ))}
                  </Select>

                  <Select
                    wrapperClassName="w-full"
                    value={filter.operator}
                    aria-label="Toán tử"
                    onChange={(event) =>
                      updateFilter(groupIndex, filterIndex, {
                        ...filter,
                        operator: event.target.value as ReportFilter['operator'],
                        values: [],
                      })
                    }
                  >
                    {operators.map((item) => (
                      <option key={item.value} value={item.value}>
                        {item.label}
                      </option>
                    ))}
                  </Select>

                  {spec.values === 0 ? (
                    <span className="flex h-9 items-center text-sm text-muted-foreground">
                      Không cần giá trị
                    </span>
                  ) : spec.values === 2 ? (
                    <div className="flex gap-2">
                      <Input
                        type="date"
                        value={filter.values[0] ?? ''}
                        aria-label="Từ ngày"
                        onChange={(event) =>
                          updateFilter(groupIndex, filterIndex, {
                            ...filter,
                            values: [event.target.value, filter.values[1] ?? ''],
                          })
                        }
                      />
                      <Input
                        type="date"
                        value={filter.values[1] ?? ''}
                        aria-label="Đến ngày"
                        onChange={(event) =>
                          updateFilter(groupIndex, filterIndex, {
                            ...filter,
                            values: [filter.values[0] ?? '', event.target.value],
                          })
                        }
                      />
                    </div>
                  ) : spec.values === 'many' ? (
                    <Input
                      placeholder="Giá trị, cách nhau bằng dấu phẩy"
                      value={describeValues(filter.values)}
                      aria-label="Danh sách giá trị"
                      onChange={(event) =>
                        updateFilter(groupIndex, filterIndex, {
                          ...filter,
                          values: event.target.value
                            .split(',')
                            .map((value) => value.trim())
                            .filter(Boolean),
                        })
                      }
                    />
                  ) : (
                    <Input
                      type={option?.type === 'DATE' ? 'date' : option?.type === 'NUMBER' ? 'number' : 'text'}
                      placeholder={filter.operator === 'CONTAINS' ? 'Từ khoá' : 'Giá trị'}
                      value={filter.values[0] ?? ''}
                      aria-label="Giá trị"
                      onChange={(event) =>
                        updateFilter(groupIndex, filterIndex, {
                          ...filter,
                          values: [event.target.value],
                        })
                      }
                    />
                  )}

                  <AdminButton
                    type="button"
                    variant="ghost"
                    size="icon"
                    className="text-destructive"
                    aria-label="Xoá điều kiện"
                    onClick={() => removeFilter(groupIndex, filterIndex)}
                  >
                    <Trash2 className="h-4 w-4" />
                  </AdminButton>
                </div>
              )
            })}
          </div>

          <AdminButton
            type="button"
            variant="ghost"
            size="sm"
            className="mt-2"
            disabled={group.filters.length >= MAX_FILTERS_PER_GROUP}
            onClick={() => addFilter(groupIndex)}
          >
            <Plus className="h-4 w-4" />
            Thêm điều kiện
          </AdminButton>
        </div>
      ))}

      <div className="flex flex-wrap items-center gap-2">
        <AdminButton
          type="button"
          variant="outline"
          size="sm"
          disabled={groups.length >= MAX_FILTER_GROUPS}
          onClick={addGroup}
        >
          <Plus className="h-4 w-4" />
          Thêm nhóm điều kiện
        </AdminButton>
        {groups.length >= MAX_FILTER_GROUPS && (
          <span className="text-xs text-muted-foreground">Tối đa {MAX_FILTER_GROUPS} nhóm</span>
        )}
        {error && <span className="text-xs text-destructive">{error}</span>}
      </div>

      {groups.length > 0 && (
        <p className="text-xs text-muted-foreground">
          Mô tả:{' '}
          {groups
            .map((group) =>
              group.filters
                .map((filter) => {
                  const field =
                    dataset.filters.find((item) => item.key === filter.field)?.label ?? filter.field
                  const values = describeValues(filter.values)
                  return `${field} ${OPERATOR_LABELS[filter.operator]}${values ? ` ${values}` : ''}`
                })
                .join(` ${group.operator === 'OR' ? 'HOẶC' : 'VÀ'} `),
            )
            .join(' VÀ ')}
        </p>
      )}
    </div>
  )
}