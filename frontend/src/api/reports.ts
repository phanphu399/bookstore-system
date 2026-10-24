import { http } from '@/api/client.ts'
import type {
  ReportCatalogResponse,
  ReportQueryRequest,
  ReportResponse,
} from '@/types/report.ts'

/**
 * Báo cáo quản trị tùy biến (/api/admin/reports).
 *
 * Cùng một cấu hình `ReportQueryRequest` dùng cho cả xem trên màn hình và xuất file, nên
 * file xuất ra luôn khớp với thứ admin vừa xem.
 */
export const reportsApi = {
  async catalog(): Promise<ReportCatalogResponse> {
    const { data } = await http.get<ReportCatalogResponse>('/admin/reports/catalog')
    return data
  },

  async query(request: ReportQueryRequest): Promise<ReportResponse> {
    const { data } = await http.post<ReportResponse>('/admin/reports/query', request)
    return data
  },

  /** `format` chỉ nhận `csv` hoặc `xlsx`; PDF/in làm ở trình duyệt. */
  async export(request: ReportQueryRequest, format: 'csv' | 'xlsx'): Promise<Blob> {
    const { data } = await http.post<Blob>('/admin/reports/export', { report: request, format }, {
      responseType: 'blob',
    })
    return data
  },
}