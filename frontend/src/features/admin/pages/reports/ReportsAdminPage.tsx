import { useEffect, useMemo, useState } from 'react'
import { ChevronDown, ChevronRight, Download, Printer, RefreshCw, SlidersHorizontal } from 'lucide-react'
import { errorMessage } from '@/api/client.ts'
import { downloadBlob } from '@/lib/csv.ts'
import { formatDateTime } from '@/lib/format.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { AdminButton } from '@/features/admin/ui/AdminButton.tsx'
import { Alert } from '@/features/shared/ui/Alert.tsx'
import { Badge } from '@/features/shared/ui/Badge.tsx'
import { EmptyState } from '@/features/shared/ui/EmptyState.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { PageHeader } from '@/features/shared/ui/PageHeader.tsx'
import { PageSpinner } from '@/features/shared/ui/Spinner.tsx'
import type { ReportQueryRequest, ReportResponse } from '@/types/report.ts'
import { addDays, formatDateVi, todayInVietnam, validateDateRange } from './report-dates.ts'
import { isRequestEqual } from './report-metrics.ts'
import { defaultRequest, normaliseGroups } from './report-presets.ts'
import { ReportBuilderPanel } from './ReportBuilderPanel.tsx'
import { ReportCharts } from './ReportCharts.tsx'
import { ReportControlBar } from './ReportControlBar.tsx'
import { ReportDailyRevenueChart } from './ReportDailyRevenueChart.tsx'
import { ReportKpiStrip } from './ReportKpiStrip.tsx'
import { ReportPieChart } from './ReportPieChart.tsx'
import { ReportResultTable } from './ReportResultTable.tsx'
import { ReportSkeletons } from './ReportSkeletons.tsx'
import { useReportCatalog, useReportExport, useReportQuery } from './useReportQuery.ts'

function stamp(): string {
  const now = new Date()
  const pad = (value: number) => `${value}`.padStart(2, '0')
  return (
    `${now.getFullYear()}${pad(now.getMonth() + 1)}${pad(now.getDate())}` +
    `-${pad(now.getHours())}${pad(now.getMinutes())}`
  )
}

function hasMeaningfulSummary(data: ReportResponse): boolean {
  const totalsValues = Object.values(data.totals ?? {})
  const hasNonZeroTotal = totalsValues.some((v) => typeof v === 'number' && v !== 0)
  const hasComparisonValues = (data.comparison ?? []).some(
    (c) => c.current !== 0 || c.previous !== 0,
  )
  return hasNonZeroTotal || hasComparisonValues
}

/**
 * Trang phân tích & báo cáo tùy biến (/admin/reports).
 *
 * Tách biệt rõ 3 trạng thái: `draft` (cấu hình đang chỉnh), `applied` (cấu hình đang chạy)
 * và `report.data` (dữ liệu thực tế đã nhận). Việc chỉnh sửa `draft` không làm mất kết quả
 * đang hiển thị; Làm mới / Sắp xếp / Xuất file luôn dùng `applied`.
 */
export function ReportsAdminPage() {
  const toast = useToast()
  const catalog = useReportCatalog()
  const exportMutation = useReportExport()

  const datasets = useMemo(() => catalog.data?.datasets ?? [], [catalog.data])
  const [draft, setDraft] = useState<ReportQueryRequest>(() =>
    defaultRequest(catalog.data?.datasets[0]?.key ?? 'sales'),
  )
  const [applied, setApplied] = useState<ReportQueryRequest | null>(null)
  const [advancedOpen, setAdvancedOpen] = useState(false)

  const normalisedDraft = useMemo<ReportQueryRequest>(
    () => ({ ...draft, filterGroups: normaliseGroups(draft.filterGroups) }),
    [draft],
  )

  const draftDataset = useMemo(
    () => datasets.find((item) => item.key === normalisedDraft.dataset) ?? datasets[0],
    [datasets, normalisedDraft.dataset],
  )

  const appliedDataset = useMemo(
    () =>
      applied
        ? (datasets.find((item) => item.key === applied.dataset) ?? draftDataset)
        : draftDataset,
    [applied, datasets, draftDataset],
  )

  const queryTarget = applied ?? normalisedDraft
  const report = useReportQuery(queryTarget, applied !== null)

  // Tự động chạy báo cáo mặc định ngay khi catalog tải xong lần đầu.
  useEffect(() => {
    if (!draftDataset || draft.metrics.length > 0) {
      return
    }
    const initial: ReportQueryRequest = {
      ...draft,
      dataset: draftDataset.key,
      dimensions: draftDataset.defaultDimensions,
      metrics: draftDataset.defaultMetrics,
    }
    setDraft(initial)
    setApplied(initial)
    // Chỉ khởi tạo một lần khi có dataset đầu tiên.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [draftDataset])

  const hasUnappliedChanges = useMemo(
    () => applied !== null && !isRequestEqual(normalisedDraft, applied),
    [normalisedDraft, applied],
  )

  const handleDatasetChange = (key: string) => {
    const nextDataset = datasets.find((item) => item.key === key)
    if (!nextDataset) {
      return
    }
    setDraft((prev) => ({
      ...prev,
      dataset: key,
      dimensions: nextDataset.defaultDimensions,
      metrics: nextDataset.defaultMetrics,
      filterGroups: [],
      sortMetric: undefined,
    }))
  }

  const handleApply = () => {
    const dateCheck = validateDateRange(normalisedDraft.from, normalisedDraft.to)
    if (!dateCheck.valid) {
      toast.error(dateCheck.fromError ?? dateCheck.toError ?? dateCheck.rangeError ?? 'Khoảng ngày không hợp lệ')
      return
    }
    if (normalisedDraft.metrics.length === 0) {
      toast.error('Chọn ít nhất một chỉ số trước khi áp dụng')
      return
    }
    if (applied && isRequestEqual(normalisedDraft, applied)) {
      void report.refetch()
      return
    }
    setApplied(normalisedDraft)
  }

  const handleRefresh = () => {
    if (!applied || report.isFetching) {
      return
    }
    void report.refetch()
  }

  const handleSort = (metric: string) => {
    if (!applied) {
      return
    }
    const nextDesc = applied.sortMetric === metric ? !applied.sortDesc : true
    setApplied({
      ...applied,
      sortMetric: metric,
      sortDesc: nextDesc,
    })
    // Chỉ đồng bộ sort trên draft nếu draft đang cùng dataset để không ghi đè thay đổi khác.
    setDraft((prev) =>
      prev.dataset === applied.dataset
        ? { ...prev, sortMetric: metric, sortDesc: nextDesc }
        : prev,
    )
  }

  const handleExport = async (format: 'csv' | 'xlsx') => {
    if (!applied) {
      return
    }
    try {
      const blob = await exportMutation.mutateAsync({ request: applied, format })
      const name = `${appliedDataset?.key ?? 'bao-cao'}-${applied.from}-${applied.to}-${stamp()}.${format}`
      downloadBlob(name, blob)
      toast.success('Đã tải file báo cáo', name)
    } catch (error) {
      toast.error('Không xuất được báo cáo', errorMessage(error))
    }
  }

  const handleWidenTo90Days = () => {
    const today = todayInVietnam()
    const next: ReportQueryRequest = {
      ...normalisedDraft,
      from: addDays(today, -89),
      to: today,
    }
    setDraft(next)
    setApplied(next)
  }

  const handleClearFiltersAndRun = () => {
    const next: ReportQueryRequest = {
      ...normalisedDraft,
      filterGroups: [],
    }
    setDraft(next)
    setApplied(next)
  }

  if (catalog.isLoading) {
    return <PageSpinner label="Đang tải danh mục báo cáo…" />
  }

  if (catalog.isError) {
    return <ErrorState error={catalog.error} onRetry={() => catalog.refetch()} />
  }

  if (datasets.length === 0 || !draftDataset || !appliedDataset) {
    return (
      <div className="space-y-6">
        <PageHeader title="Báo cáo phân tích" />
        <EmptyState
          title="Chưa có báo cáo nào"
          description="Cần bật ít nhất một dataset báo cáo ở backend."
        />
      </div>
    )
  }

  const responseData = report.data
  const canExport = !report.isFetching && responseData !== undefined
  const exporting = exportMutation.isPending ? (exportMutation.variables?.format ?? null) : null
  const responseMatchesApplied =
    responseData !== undefined &&
    applied !== null &&
    responseData.dataset === applied.dataset &&
    responseData.from === applied.from &&
    responseData.to === applied.to &&
    responseData.granularity === applied.granularity

  const isTrulyEmpty =
    responseData !== undefined &&
    responseData.rows.length === 0 &&
    !hasMeaningfulSummary(responseData)

  return (
    <div className="space-y-5">
      {/* 1. Tiêu đề, thời điểm cập nhật và nút Làm mới */}
      <PageHeader
        title="Báo cáo phân tích"
        description={appliedDataset.description ?? 'Theo dõi chỉ số kinh doanh và tùy biến chiều phân tích theo dữ liệu thực tế.'}
        actions={
          <div className="flex flex-wrap items-center gap-2" data-print-hide="true">
            <span className="text-xs text-muted-foreground mr-1" aria-live="polite">
              {report.isFetching
                ? 'Đang cập nhật dữ liệu…'
                : responseData?.generatedAt
                  ? `Cập nhật lúc ${formatDateTime(responseData.generatedAt)}`
                  : 'Chưa có dữ liệu'}
            </span>
            <AdminButton
              type="button"
              variant="outline"
              size="sm"
              disabled={!applied || report.isFetching}
              loading={report.isFetching}
              onClick={handleRefresh}
            >
              <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
              Làm mới
            </AdminButton>
            <AdminButton
              type="button"
              variant="outline"
              size="sm"
              disabled={!canExport}
              loading={exporting === 'csv'}
              onClick={() => handleExport('csv')}
            >
              <Download className="h-3.5 w-3.5" aria-hidden="true" />
              CSV
            </AdminButton>
            <AdminButton
              type="button"
              variant="outline"
              size="sm"
              disabled={!canExport}
              loading={exporting === 'xlsx'}
              onClick={() => handleExport('xlsx')}
            >
              <Download className="h-3.5 w-3.5" aria-hidden="true" />
              Excel
            </AdminButton>
            <AdminButton
              type="button"
              variant="outline"
              size="sm"
              disabled={!canExport}
              onClick={() => window.print()}
            >
              <Printer className="h-3.5 w-3.5" aria-hidden="true" />
              In / PDF
            </AdminButton>
          </div>
        }
      />

      {/* 2. Thanh điều khiển chính */}
      <ReportControlBar
        datasets={datasets}
        draft={normalisedDraft}
        applied={applied}
        hasUnappliedChanges={hasUnappliedChanges}
        isFetching={report.isFetching}
        onDatasetChange={handleDatasetChange}
        onChangeDraft={setDraft}
        onApply={handleApply}
      />

      {/* Cảnh báo nếu dữ liệu đang hiển thị khác cấu hình vừa yêu cầu hoặc refetch bị lỗi */}
      {responseData && applied && !responseMatchesApplied && (
        <Alert variant="info" title="Đang hiển thị kết quả của cấu hình trước đó">
          Số liệu bên dưới thuộc{' '}
          <strong>
            {responseData.datasetLabel} ({formatDateVi(responseData.from)} –{' '}
            {formatDateVi(responseData.to)})
          </strong>
          {report.isFetching ? ' trong khi đang tải dữ liệu mới.' : '.'}
        </Alert>
      )}

      {report.isError && responseData && (
        <Alert variant="destructive" title="Không làm mới được dữ liệu">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <span>{errorMessage(report.error)} — đang giữ số liệu gần nhất.</span>
            <AdminButton
              type="button"
              variant="outline"
              size="sm"
              onClick={() => report.refetch()}
            >
              Thử lại
            </AdminButton>
          </div>
        </Alert>
      )}

      {/* 3, 4, 5. Nội dung phân tích: KPI -> Biểu đồ & Nhóm -> Bảng chi tiết */}
      {applied && (
        <>
          {report.isLoading && !responseData ? (
            <ReportSkeletons />
          ) : report.isError && !responseData ? (
            <ErrorState error={report.error} onRetry={() => report.refetch()} />
          ) : isTrulyEmpty ? (
            <EmptyState
              title="Không có dữ liệu trong khoảng thời gian này"
              description="Không tìm thấy bản ghi nào khớp với bộ lọc và khoảng ngày đang áp dụng."
              action={
                <div className="flex flex-wrap items-center justify-center gap-2 pt-1">
                  <AdminButton type="button" variant="outline" size="sm" onClick={handleWidenTo90Days}>
                    Mở rộng 90 ngày gần nhất
                  </AdminButton>
                  {applied.filterGroups.length > 0 && (
                    <AdminButton
                      type="button"
                      variant="ghost"
                      size="sm"
                      onClick={handleClearFiltersAndRun}
                    >
                      Xoá điều kiện lọc
                    </AdminButton>
                  )}
                </div>
              }
            />
          ) : responseData ? (
            <div className="space-y-6">
              {/* 3. KPI nổi bật */}
              <ReportKpiStrip data={responseData} />

              {/* 4. Biểu đồ xu hướng, doanh thu theo ngày & cơ cấu tròn */}
              <ReportCharts data={responseData} />

              <ReportDailyRevenueChart dataset={appliedDataset} applied={applied} />

              <ReportPieChart dataset={appliedDataset} applied={applied} />

              {/* 5. Bảng dữ liệu chi tiết */}
              {responseData.rows.length > 0 ? (
                <ReportResultTable
                  data={responseData}
                  onSort={handleSort}
                  sortMetric={applied.sortMetric}
                  sortDesc={applied.sortDesc}
                />
              ) : (
                <div className="rounded-xl border border-border bg-card p-6 text-center text-sm text-muted-foreground">
                  Không có dòng chi tiết nào trong bảng, nhưng số liệu tổng hợp và đối chiếu kỳ
                  trước vẫn được giữ ở phía trên.
                </div>
              )}
            </div>
          ) : null}
        </>
      )}

      {/* 6. Cấu hình nâng cao (thu gọn mặc định để không đẩy số liệu xuống dưới) */}
      <section
        aria-label="Cấu hình báo cáo nâng cao"
        className="rounded-xl border border-border bg-card"
        data-print-hide="true"
      >
        <button
          type="button"
          className="flex w-full items-center justify-between gap-3 px-4 py-3 text-left hover:bg-muted/40 rounded-xl transition-colors"
          aria-expanded={advancedOpen}
          onClick={() => setAdvancedOpen((prev) => !prev)}
        >
          <div className="flex flex-wrap items-center gap-2">
            <SlidersHorizontal className="h-4 w-4 text-muted-foreground" aria-hidden="true" />
            <span className="text-sm font-semibold text-foreground">Cấu hình nâng cao</span>
            <Badge variant="secondary">{normalisedDraft.dimensions.length} chiều</Badge>
            <Badge variant="secondary">{normalisedDraft.metrics.length} chỉ số</Badge>
          </div>
          {advancedOpen ? (
            <ChevronDown className="h-4 w-4 text-muted-foreground shrink-0" aria-hidden="true" />
          ) : (
            <ChevronRight className="h-4 w-4 text-muted-foreground shrink-0" aria-hidden="true" />
          )}
        </button>

        {advancedOpen && (
          <div className="space-y-6 border-t border-border p-4">
            <ReportBuilderPanel
              dataset={draftDataset}
              request={normalisedDraft}
              onChange={setDraft}
              onRun={handleApply}
              isRunning={report.isFetching}
              canRun={
                validateDateRange(normalisedDraft.from, normalisedDraft.to).valid &&
                normalisedDraft.metrics.length > 0
              }
            />
          </div>
        )}
      </section>
    </div>
  )
}
