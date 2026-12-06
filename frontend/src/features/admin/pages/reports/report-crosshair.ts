import type { MouseHandlerDataParam } from 'recharts/types/synchronisation/types'

/** Thuộc tính nét đứt dùng chung cho đường gióng toạ độ X/Y trên biểu đồ. */
export const CROSSHAIR_LINE_PROPS = {
  strokeDasharray: '4 3',
  strokeWidth: 1.25,
  strokeOpacity: 0.7,
  ifOverflow: 'discard' as const,
}

/** Lấy chỉ số điểm dữ liệu đang được trỏ chuột trong vùng biểu đồ Recharts. */
export function resolveActiveIndex(state: MouseHandlerDataParam, length: number): number | null {
  if (!state?.isTooltipActive) {
    return null
  }
  const raw = state.activeTooltipIndex
  const idx = typeof raw === 'number' ? raw : typeof raw === 'string' ? Number(raw) : Number.NaN
  if (!Number.isInteger(idx) || idx < 0 || idx >= length) {
    return null
  }
  return idx
}
