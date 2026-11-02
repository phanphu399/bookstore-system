import { useMutation, useQuery } from '@tanstack/react-query'
import { reportsApi } from '@/api/reports.ts'
import { errorMessage } from '@/api/client.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import type { ReportQueryRequest } from '@/types/report.ts'

/**
 * Catalog báo cáo: danh sách dataset + chiều/chỉ số/trường lọc hợp lệ.
 *
 * Gần như không đổi theo thời gian nên `staleTime` dài; báo cáo mới thêm dataset sẽ
 * tự hiện sau 5 phút mà không cần tải lại trang.
 */
export function useReportCatalog() {
  return useQuery({
    queryKey: queryKeys.reportCatalog,
    queryFn: reportsApi.catalog,
    staleTime: 5 * 60 * 1000,
  })
}

/**
 * Chạy báo cáo theo cấu hình hiện tại.
 *
 * `enabled` cho phép giữ cấu hình trong thanh địa chỉ mà chưa chạy, để admin sửa xong
 * bấm "Xem báo cáo" mới tốn một lượt truy vấn.
 */
export function useReportQuery(request: ReportQueryRequest, enabled: boolean) {
  return useQuery({
    queryKey: queryKeys.reportQuery(request),
    queryFn: () => reportsApi.query(request),
    enabled,
  })
}

/** Xuất file cùng cấu hình đang xem; trả tên file để hiện toast cho biết đã tải gì. */
export function useReportExport() {
  return useMutation({
    mutationFn: ({ request, format }: { request: ReportQueryRequest; format: 'csv' | 'xlsx' }) =>
      reportsApi.export(request, format),
  })
}

export { errorMessage }