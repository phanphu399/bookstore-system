import type { ReportFilterGroup, ReportGranularity, ReportQueryRequest } from '@/types/report.ts'

/**
 * Cấu hình báo cáo đã lưu.
 *
 * Lưu ở `localStorage` chứ không tạo bảng preset ở server: preset là tiện ích cá nhân
 * của từng admin, không phải dữ liệu nghiệp vụ cần sao lưu/đồng bộ giữa các máy.
 */
export interface ReportPreset {
  id: string
  name: string
  request: ReportQueryRequest
  savedAt: string
}

const STORAGE_KEY = 'bookstore.report-presets.v1'

function readStorage(): ReportPreset[] {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY)
    if (!raw) {
      return []
    }
    const parsed: unknown = JSON.parse(raw)
    if (!Array.isArray(parsed)) {
      return []
    }
    // Chỉ giữ lại mục đúng cấu trúc: dữ liệu localStorage có thể do người dùng sửa tay
    // hoặc còn sót từ phiên bản cũ.
    return parsed.filter(isPreset)
  } catch {
    return []
  }
}

function isPreset(value: unknown): value is ReportPreset {
  if (!value || typeof value !== 'object') {
    return false
  }
  const preset = value as Partial<ReportPreset>
  return (
    typeof preset.id === 'string' &&
    typeof preset.name === 'string' &&
    typeof preset.request === 'object' &&
    preset.request !== null
  )
}

function writeStorage(presets: ReportPreset[]): boolean {
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(presets))
    return true
  } catch {
    // Safari ẩn danh và chế độ riêng tư chặn localStorage; báo cáo vẫn dùng được bình
    // thường, chỉ mất chức năng lưu preset.
    return false
  }
}

export function loadPresets(): ReportPreset[] {
  return readStorage().sort((a, b) => b.savedAt.localeCompare(a.savedAt))
}

export function savePreset(name: string, request: ReportQueryRequest): ReportPreset[] {
  const preset: ReportPreset = {
    id: `preset-${Date.now().toString(36)}`,
    name,
    request,
    savedAt: new Date().toISOString(),
  }
  const presets = [preset, ...readStorage()]
  writeStorage(presets)
  return presets.sort((a, b) => b.savedAt.localeCompare(a.savedAt))
}

export function deletePreset(id: string): ReportPreset[] {
  const presets = readStorage().filter((preset) => preset.id !== id)
  writeStorage(presets)
  return presets
}

/** Cấu hình mặc định khi vào trang: doanh thu 30 ngày gần nhất, gom theo ngày. */
export function defaultRequest(dataset: string): ReportQueryRequest {
  const today = new Date()
  const from = new Date()
  from.setDate(from.getDate() - 29)
  return {
    dataset,
    from: toIso(from),
    to: toIso(today),
    granularity: 'DAY' as ReportGranularity,
    dimensions: [],
    metrics: [],
    filterGroups: [],
    compare: true,
  }
}

function toIso(date: Date): string {
  const year = date.getFullYear()
  const month = `${date.getMonth() + 1}`.padStart(2, '0')
  const day = `${date.getDate()}`.padStart(2, '0')
  return `${year}-${month}-${day}`
}

/** Bỏ các nhóm không còn điều kiện để request gửi lên gọn và dễ đọc khi lưu preset. */
export function normaliseGroups(groups: ReportFilterGroup[]): ReportFilterGroup[] {
  return groups
    .map((group) => ({
      operator: group.operator,
      filters: group.filters.filter((filter) => filter.field && filter.operator),
    }))
    .filter((group) => group.filters.length > 0)
}