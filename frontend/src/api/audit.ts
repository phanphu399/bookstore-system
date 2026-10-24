import { http } from '@/api/client.ts'
import { cleanParams } from '@/lib/params.ts'
import type { PageResponse } from '@/types/api.ts'
import type {
  AuditLogFilter,
  AuditLogListQuery,
  AuditLogResponse,
  AuditSummaryResponse,
  UserAuditLogQuery,
} from '@/types/audit.ts'

/** Nhật ký hoạt động người dùng (/api/admin/audit-logs) — admin. */
export const auditLogsApi = {
  async search(query: AuditLogListQuery): Promise<PageResponse<AuditLogResponse>> {
    const { data } = await http.get<PageResponse<AuditLogResponse>>('/admin/audit-logs', {
      params: cleanParams(query),
    })
    return data
  },
  /** Nhật ký hoạt động của một người dùng — modal xem chi tiết ở trang Quản lý người dùng. */
  async forUser(query: UserAuditLogQuery): Promise<PageResponse<AuditLogResponse>> {
    const { userId, ...params } = query
    const { data } = await http.get<PageResponse<AuditLogResponse>>(`/users/${userId}/audit-logs`, {
      params: cleanParams(params),
    })
    return data
  },
  /**
   * Xuất CSV ở server theo đúng bộ lọc đang xem (tối đa 1000 dòng mỗi lần) — bảng trên
   * giao diện chỉ hiện 20 dòng nên xuất bên client sẽ thiếu dữ liệu.
   */
  async exportCsv(filter: AuditLogFilter, limit = 1000): Promise<Blob> {
    const { data } = await http.get<Blob>('/admin/audit-logs/export', {
      params: cleanParams({ ...filter, limit }),
      responseType: 'blob',
    })
    return data
  },
  async summary(since?: string): Promise<AuditSummaryResponse> {
    const { data } = await http.get<AuditSummaryResponse>('/admin/audit-logs/summary', {
      params: cleanParams({ since }),
    })
    return data
  },
}

export type { AuditLogListQuery, AuditLogResponse, AuditSummaryResponse }
