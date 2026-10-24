/** Loại bỏ param rỗng/undefined trước khi gửi query (giữ 0 và false). */
export function cleanParams(params: object): Record<string, unknown> {
  const result: Record<string, unknown> = {}
  for (const [key, value] of Object.entries(params)) {
    if (value === undefined || value === null || value === '') continue
    if (Array.isArray(value) && value.length === 0) continue
    result[key] = value
  }
  return result
}
