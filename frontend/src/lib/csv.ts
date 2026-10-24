/** Xuất dữ liệu bảng admin ra file CSV (docs UC #16) — tương thích Excel tiếng Việt. */

/**
 * Escape một ô CSV theo RFC 4180: bao `"` khi có dấu phẩy, nháy kép hoặc xuống dòng;
 * nhân đôi `"` bên trong; gạch xuống dòng CRLF.
 */
export function csvCell(value: unknown): string {
  const text = value == null ? '' : String(value)
  if (/[",\r\n]/.test(text)) {
    return `"${text.replace(/"/g, '""')}"`
  }
  return text
}

/** Một dòng CSV từ các giá trị đã escape sẵn. */
export function csvRow(cells: string[]): string {
  return cells.join(',') + '\r\n'
}

/** Tạo và tải xuống file CSV có BOM UTF-8 (hiển thị đúng tiếng Việt trong Excel). */
export function downloadCsv(filename: string, headers: string[], rows: unknown[][]): void {
  const content =
    '\uFEFF' + csvRow(headers) + rows.map((row) => csvRow(row.map(csvCell))).join('')
  const blob = new Blob([content], { type: 'text/csv;charset=utf-8;' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  URL.revokeObjectURL(url)
}

/** Tải file CSV do server sinh (endpoint /export) xuống máy của admin. */
export function downloadBlob(filename: string, blob: Blob): void {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  URL.revokeObjectURL(url)
}
