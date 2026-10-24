import { http } from '@/api/client.ts'
import type { ImportResource, ImportResultResponse } from '@/types/catalog.ts'

/**
 * Nhập danh mục từ file. File được parse và kiểm tra ở backend chứ không phải ở
 * trình duyệt: chỉ backend mới biết dữ liệu nào đã tồn tại, và chỉ backend mới
 * tạo được quan hệ (tác giả/NXB/danh mục) trong cùng transaction với dòng sách.
 */
export const catalogImportApi = {
  async upload(resource: ImportResource, file: File): Promise<ImportResultResponse> {
    const form = new FormData()
    form.append('file', file)
    // Ghi đè Content-Type: instance http đặt mặc định application/json, để nguyên
    // vậy FormData sẽ gửi sai kiểu và Spring trả 415.
    const { data } = await http.post<ImportResultResponse>(`/${resource}/import`, form, {
      headers: { 'Content-Type': 'multipart/form-data' },
      // Nhập file lớn còn lâu hơn request thường nên cho nhiều thời gian hơn.
      timeout: 120000,
    })
    return data
  },
}