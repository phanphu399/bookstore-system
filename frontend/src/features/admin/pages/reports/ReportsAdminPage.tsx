import { useEffect, useMemo, useState } from 'react'
import { errorMessage } from '@/api/client.ts'
import { downloadBlob } from '@/lib/csv.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { AdminButton } from '@/features/admin/ui/AdminButton.tsx'
import { EmptyState } from '@/features/shared/ui/EmptyState.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { PageHeader } from '@/features/shared/ui/PageHeader.tsx'
import { PageSpinner } from '@/features/shared/ui/Spinner.tsx'
import type { ReportQueryRequest } from '@/types/report.ts'
import { defaultRequest, normaliseGroups } from './report-presets.ts'
import { ReportBuilderPanel } from './ReportBuilderPanel.tsx'
import { ReportCharts } from './ReportCharts.tsx'
import { ReportFilterEditor } from './ReportFilterEditor.tsx'
import { ReportPresetBar } from './ReportPresetBar.tsx'
import { ReportResultTable } from './ReportResultTable.tsx'
import { useReportCatalog, useReportExport, useReportQuery } from './useReportQuery.ts'

/** Ngày sinh file: yyyyMMdd-HHmm để dễ tìm nhiều bản xuất cùng ngày. */
function stamp(): string {
  const now = new Date()
  const pad = (value: number) => `${value}`.padStart(2, '0')
  return (
    `${now.getFullYear()}${pad(now.getMonth() + 1)}${pad(now.getDate())}` +
    `-${pad(now.getHours())}${pad(now.getMinutes())}`
  )
}

/**
 * Trang báo cáo tùy biến.
 *
 * Cấu hình được gửi lên server để chạy báo cáo; toàn bộ chiều/chỉ số chỉ lấy từ catalog
 * nên frontend không cần biết cấu trúc bảng của từng dataset.
 */
export function ReportsAdminPage() {
  const toast = useToast()
  const catalog = useReportCatalog()
  const exportMutation = useReportExport()

  // useMemo để `datasets` không tạo mảng mới mỗi lần render, tránh vô hiệu hoá memo
  // phía dưới và làm useMemo trong ReportBuilderPanel tính lại vô nghĩa.
  const datasets = useMemo(() => catalog.data?.datasets ?? [], [catalog.data])
  const [request, setRequest] = useState<ReportQueryRequest>(() =>
    defaultRequest(catalog.data?.datasets[0]?.key ?? 'sales'),
  )
  const [applied, setApplied] = useState<ReportQueryRequest | null>(null)

  // Cấu hình đang sửa có thể để trống chỉ số để người dùng chọn, nên chỉ chạy query
  // sau khi bấm nút; cấu hình đã chạy mới dùng cho biểu đồ, bảng và xuất file.
  const validRequest = useMemo(
    () => ({ ...request, filterGroups: normaliseGroups(request.filterGroups) }),
    [request],
  )
  const canRun = validRequest.dataset !== '' && validRequest.metrics.length > 0
  const report = useReportQuery(applied ?? validRequest, applied !== null)

  const dataset = useMemo(
    () => datasets.find((item) => item.key === validRequest.dataset) ?? datasets[0],
    [datasets, validRequest.dataset],
  )

  // Lần đầu vào trang chưa có chỉ số nào được chọn: lấy bộ mặc định do dataset khai báo
  // (doanh thu + số đơn, gom theo ngày…) và chạy luôn để admin thấy ngay một báo cáo mẫu,
  // thay vì màn hình trống chờ bấm "Xem báo cáo".
  useEffect(() => {
    if (!dataset || request.metrics.length > 0) {
      return
    }
    const next: ReportQueryRequest = {
      ...request,
      dimensions: dataset.defaultDimensions,
      metrics: dataset.defaultMetrics,
    }
    setRequest(next)
    setApplied(next)
    // Chỉ chạy khi dataset đổi lần đầu; `request` chỉ đọc một lần nên không đưa vào deps.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [dataset])

  const handleDatasetChange = (key: string) => {
    const next = datasets.find((item) => item.key === key)
    if (!next) {
      return
    }
    // Đổi dataset phải bỏ chiều/chỉ số/trường lọc cũ vì mỗi dataset có bộ trường riêng;
    // nếu không, server sẽ trả 400 về thuộc tính không hợp lệ.
    setRequest({
      ...validRequest,
      dataset: key,
      dimensions: next.defaultDimensions,
      metrics: next.defaultMetrics,
      filterGroups: [],
    })
    setApplied(null)
  }

  const runReport = () => {
    if (!canRun) {
      toast.error('Chọn ít nhất một chỉ số trước khi chạy báo cáo')
      return
    }
    if (validRequest.from && validRequest.to && validRequest.from > validRequest.to) {
      toast.error('Ngày bắt đầu phải trước hoặc bằng ngày kết thúc')
      return
    }
    setApplied(validRequest)
  }

  const handleSort = (metric: string) => {
    const next = {
      ...validRequest,
      sortMetric: metric,
      sortDesc: validRequest.sortMetric === metric ? !validRequest.sortDesc : true,
    }
    setRequest(next)
    setApplied(next)
  }

  const handleExport = async (format: 'csv' | 'xlsx') => {
    if (!applied) {
      return
    }
    try {
      const blob = await exportMutation.mutateAsync({ request: applied, format })
      const name = `${dataset?.key ?? 'bao-cao'}-${applied.from}-${applied.to}-${stamp()}.${format}`
      downloadBlob(name, blob)
      toast.success('Đã tải file báo cáo', name)
    } catch (error) {
      toast.error('Không xuất được báo cáo', errorMessage(error))
    }
  }

  if (catalog.isLoading) {
    return <PageSpinner label="Đang tải danh mục báo cáo…" />
  }

  if (catalog.isError) {
    return <ErrorState error={catalog.error} onRetry={() => catalog.refetch()} />
  }

  if (datasets.length === 0 || !dataset) {
    return (
      <div className="space-y-6">
        <PageHeader title="Báo cáo" />
        <EmptyState
          title="Chưa có báo cáo nào"
          description="Cần bật ít nhất một dataset báo cáo ở backend."
        />
      </div>
    )
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="Báo cáo"
        description="Tự chọn chiều, chỉ số và điều kiện để xem hoặc xuất dữ liệu."
      />

      <ReportBuilderPanel
        datasets={datasets}
        dataset={dataset}
        request={validRequest}
        onDatasetChange={handleDatasetChange}
        onChange={(next) => {
          setRequest(next)
          setApplied(null)
        }}
        onRun={runReport}
        isRunning={report.isFetching}
      />

      {dataset.filters.length > 0 && (
        <div className="rounded-xl border border-border bg-card p-4">
          <div className="mb-3 flex flex-wrap items-center gap-2">
            <h2 className="text-sm font-semibold text-foreground">Điều kiện lọc</h2>
            {validRequest.filterGroups.length > 0 && (
              <AdminButton
                type="button"
                variant="ghost"
                size="sm"
                onClick={() => {
                  setRequest({ ...validRequest, filterGroups: [] })
                  setApplied(null)
                }}
              >
                Xoá tất cả
              </AdminButton>
            )}
          </div>
          <ReportFilterEditor
            dataset={dataset}
            groups={validRequest.filterGroups}
            onChange={(filterGroups) => {
              setRequest({ ...validRequest, filterGroups })
              setApplied(null)
            }}
          />
        </div>
      )}

      {applied && (
        <>
          <ReportPresetBar
            request={applied}
            dataset={dataset}
            onApply={(preset) => {
              setRequest(preset)
              setApplied(preset)
            }}
            onPrint={() => window.print()}
            onExport={handleExport}
            exporting={exportMutation.isPending ? (exportMutation.variables?.format ?? null) : null}
            canExport={!report.isFetching && report.data !== undefined}
          />

          {report.isLoading ? (
            <PageSpinner label="Đang chạy báo cáo…" />
          ) : report.isError ? (
            <ErrorState error={report.error} onRetry={() => report.refetch()} />
          ) : report.data && report.data.rows.length > 0 ? (
            <>
              <ReportCharts data={report.data} />
              <ReportResultTable
                data={report.data}
                onSort={handleSort}
                sortMetric={applied.sortMetric}
                sortDesc={applied.sortDesc}
              />
            </>
          ) : (
            <EmptyState
              title="Không có dữ liệu"
              description="Không có bản ghi nào khớp với cấu hình này. Hãy thử nới rộng khoảng thời gian hoặc bỏ bớt điều kiện lọc."
            />
          )}
        </>
      )}
    </div>
  )
}