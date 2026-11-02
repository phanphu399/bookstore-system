import { useEffect, useState, type FormEvent } from 'react'
import { useSearchParams } from 'react-router-dom'
import { useMutation, useQuery } from '@tanstack/react-query'
import {
  Activity,
  AlertTriangle,
  CalendarRange,
  Download,
  LogIn,
  Pencil,
  RotateCcw,
  Search,
} from 'lucide-react'
import { auditLogsApi } from '@/api/audit.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { formatDateTime } from '@/lib/format.ts'
import { downloadBlob } from '@/lib/csv.ts'
import {
  AUDIT_ACTIONS,
  AUDIT_ACTION_LABELS,
  AUDIT_RESOURCES,
  AUDIT_RESOURCE_LABELS,
  AUDIT_STATUSES,
  isGenericAuditAction,
  type AuditAction,
  type AuditLogResponse,
  type AuditResource,
  type AuditStatus,
} from '@/types/audit.ts'
import { Badge } from '@/features/shared/ui/Badge.tsx'
import { AuditLogDetailDialog } from '@/features/admin/components/AuditLogDetailDialog.tsx'
import { AdminButton } from '@/features/admin/ui/AdminButton.tsx'
import { EmptyState } from '@/features/shared/ui/EmptyState.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { PageHeader } from '@/features/shared/ui/PageHeader.tsx'
import { Pagination } from '@/features/shared/ui/Pagination.tsx'
import { Select } from '@/features/shared/ui/Select.tsx'
import { TableSkeleton } from '@/features/shared/ui/Skeleton.tsx'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/features/shared/ui/Table.tsx'
import { cn } from '@/lib/utils.ts'

const PAGE_SIZE = 20

/** Ngày (yyyy-MM-dd) → ISO instant để backend hiểu đúng mốc bắt đầu trong ngày. */
const startOfDay = (date: string): string => new Date(`${date}T00:00:00`).toISOString()
/** Ngày (yyyy-MM-dd) → ISO instant của 23:59:59.999, tức hết ngày đó. */
const endOfDay = (date: string): string => new Date(`${date}T23:59:59.999`).toISOString()

function daysAgo(days: number): string {
  const date = new Date()
  date.setDate(date.getDate() - days)
  return date.toISOString().slice(0, 10)
}

/** Khoảng thời gian nhanh: admin hay hỏi "hôm nay / tuần qua" chứ không muốn bấm lịch. */
const DATE_PRESETS: { label: string; from: () => string; to: () => string }[] = [
  { label: 'Hôm nay', from: () => daysAgo(0), to: () => daysAgo(0) },
  { label: '7 ngày', from: () => daysAgo(6), to: () => daysAgo(0) },
  { label: '30 ngày', from: () => daysAgo(29), to: () => daysAgo(0) },
]

interface SummaryCard {
  label: string
  value: number
  icon: typeof Activity
  className?: string
}

/**
 * Nhật ký hoạt động: mọi thao tác của người dùng, ưu tiên mô tả tiếng Việt (docs/12-security.md §10, V54).
 *
 * Toàn bộ bộ lọc nằm trên URL để admin gửi link "xem đúng đoạn log này" cho nhau, và
 * để giữ nguyên bộ lọc khi mở chi tiết rồi quay lại danh sách.
 */
export function AuditLogsAdminPage() {
  const [searchParams, setSearchParams] = useSearchParams()

  // Đọc trạng thái từ URL (kể cả khi mở từ hồ sơ người dùng hoặc từ dialog chi tiết).
  const query = searchParams.get('query') ?? ''
  const action = (searchParams.get('action') ?? '') as AuditAction | ''
  const resource = (searchParams.get('resource') ?? '') as AuditResource | ''
  const status = (searchParams.get('status') ?? '') as AuditStatus | ''
  const from = searchParams.get('from') ?? ''
  const to = searchParams.get('to') ?? ''
  const page = Math.max(Number(searchParams.get('page')) || 1, 1)

  const [search, setSearch] = useState(query)
  const [selected, setSelected] = useState<AuditLogResponse | null>(null)

  // Ô tìm kiếm phải theo khoá từ URL: bộ lọc khác đổi URL (đổi khu vực, bấm link
  // "mở trang nhật ký đầy đủ", quay lại bằng nút back) mà giữ state cũ thì admin
  // thấy chữ trong ô lệch với kết quả đang hiển thị. Trước đây gõ xong chưa bấm
  // "Tìm" mà đổi khu vực sẽ bị mất đúng chuỗi vừa gõ mà không có dấu hiệu gì.
  useEffect(() => setSearch(query), [query])

  /** Ghi bộ lọc lên URL; luôn quay về trang 1 trừ khi chính nó là thay đổi trang. */
  const applyFilters = (next: Partial<Record<string, string>>, keepPage = false) => {
    const params = new URLSearchParams(searchParams)
    for (const [key, value] of Object.entries(next)) {
      if (value) params.set(key, value)
      else params.delete(key)
    }
    if (!keepPage) params.delete('page')
    setSearchParams(params, { replace: true })
  }

  const params = {
    query: query || undefined,
    action: action || undefined,
    resource: resource || undefined,
    status: status || undefined,
    from: from ? startOfDay(from) : undefined,
    to: to ? endOfDay(to) : undefined,
    page,
    size: PAGE_SIZE,
  }

  const logs = useQuery({
    queryKey: queryKeys.auditLogs(params),
    queryFn: () => auditLogsApi.search(params),
  })
  const summary = useQuery({
    queryKey: queryKeys.auditSummary,
    queryFn: () => auditLogsApi.summary(),
  })

  const exportCsv = useMutation({
    mutationFn: () =>
      auditLogsApi.exportCsv({
        query: query || undefined,
        action: action || undefined,
        resource: resource || undefined,
        status: status || undefined,
        from: from ? startOfDay(from) : undefined,
        to: to ? endOfDay(to) : undefined,
      }),
    onSuccess: (blob) => {
      downloadBlob(`nhat-ky-hoat-dong-${new Date().toISOString().slice(0, 10)}.csv`, blob)
    },
  })

  const onSearch = (event: FormEvent) => {
    event.preventDefault()
    applyFilters({ query: search })
  }

  const onReset = () => {
    setSearch('')
    setSearchParams(new URLSearchParams(), { replace: true })
  }

  const hasFilters = Boolean(query || action || resource || status || from || to)
  const activePreset = DATE_PRESETS.findIndex((preset) => preset.from() === from && preset.to() === to)

  const cards: SummaryCard[] = [
    { label: 'Hoạt động (24h)', value: summary.data?.total ?? 0, icon: Activity },
    { label: 'Đăng nhập', value: summary.data?.logins ?? 0, icon: LogIn, className: 'text-emerald-600' },
    { label: 'Đăng nhập thất bại', value: summary.data?.loginFailed ?? 0, icon: AlertTriangle, className: 'text-rose-600' },
    { label: 'Thao tác ghi dữ liệu', value: summary.data?.changes ?? 0, icon: Pencil, className: 'text-indigo-600' },
    { label: 'Thao tác thất bại', value: summary.data?.failures ?? 0, icon: AlertTriangle, className: 'text-amber-600' },
  ]

  return (
    <div className="space-y-6">
      <PageHeader title="Nhật ký hoạt động" />

      <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-5">
        {cards.map((card) => {
          const Icon = card.icon
          return (
            <div key={card.label} className="rounded-xl border border-border bg-card p-4">
              <div className="flex items-center gap-2 text-muted-foreground">
                <Icon className={cn('h-4 w-4', card.className)} />
                <span className="text-xs font-medium">{card.label}</span>
              </div>
              <p className="mt-2 text-2xl font-semibold tabular-nums">{card.value.toLocaleString('vi-VN')}</p>
            </div>
          )
        })}
      </div>

      {summary.data && summary.data.topResources.length > 0 && (
        <div className="flex flex-wrap gap-2">
          {summary.data.topResources.slice(0, 6).map((item) => (
            <span
              key={item.resource}
              className="rounded-full border border-border px-3 py-1 text-xs text-muted-foreground"
            >
              {AUDIT_RESOURCE_LABELS[item.resource] ?? item.resource}:{' '}
              <span className="font-semibold tabular-nums text-foreground">{item.total}</span>
            </span>
          ))}
        </div>
      )}

      <form onSubmit={onSearch} className="space-y-3 rounded-xl border border-border bg-card p-3">
        <div className="flex flex-wrap gap-2">
          <div className="relative min-w-[220px] flex-1">
            <Search
              className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground"
              aria-hidden="true"
            />
            <Input
              value={search}
              onChange={(event) => setSearch(event.target.value)}
              placeholder="Tìm theo email, mô tả, đường dẫn, IP hoặc request-id…"
              className="pl-9"
              aria-label="Tìm nhật ký"
            />
          </div>
          <Select
            value={resource}
            onChange={(event) => applyFilters({ resource: event.target.value })}
            aria-label="Khu vực"
            wrapperClassName="w-40"
          >
            <option value="">Mọi khu vực</option>
            {AUDIT_RESOURCES.map((item) => (
              <option key={item.value} value={item.value}>
                {item.label}
              </option>
            ))}
          </Select>
          <Select
            value={action}
            onChange={(event) => applyFilters({ action: event.target.value })}
            aria-label="Hành động"
            wrapperClassName="w-48"
          >
            <option value="">Mọi hành động</option>
            {AUDIT_ACTIONS.map((item) => (
              <option key={item.value} value={item.value}>
                {item.label}
              </option>
            ))}
          </Select>
          <Select
            value={status}
            onChange={(event) => applyFilters({ status: event.target.value })}
            aria-label="Kết quả"
            wrapperClassName="w-36"
          >
            <option value="">Mọi kết quả</option>
            {AUDIT_STATUSES.map((item) => (
              <option key={item.value} value={item.value}>
                {item.label}
              </option>
            ))}
          </Select>
          <AdminButton type="submit" variant="outline">
            Tìm
          </AdminButton>
          {hasFilters && (
            <AdminButton type="button" variant="ghost" onClick={onReset}>
              <RotateCcw className="mr-1.5 h-4 w-4" />
              Xoá lọc
            </AdminButton>
          )}
          <AdminButton
            type="button"
            variant="outline"
            loading={exportCsv.isPending}
            onClick={() => exportCsv.mutate()}
            title="Xuất CSV ở server theo đúng bộ lọc đang xem (tối đa 1.000 dòng)"
          >
            {!exportCsv.isPending && <Download className="mr-1.5 h-4 w-4" />}
            Xuất CSV
          </AdminButton>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <CalendarRange className="h-4 w-4 text-muted-foreground" aria-hidden="true" />
          <Input
            type="date"
            value={from}
            max={to || undefined}
            onChange={(event) => applyFilters({ from: event.target.value })}
            className="w-44"
            aria-label="Từ ngày"
          />
          <span className="text-sm text-muted-foreground">đến</span>
          <Input
            type="date"
            value={to}
            min={from || undefined}
            onChange={(event) => applyFilters({ to: event.target.value })}
            className="w-44"
            aria-label="Đến ngày"
          />
          {DATE_PRESETS.map((preset, index) => (
            <button
              key={preset.label}
              type="button"
              onClick={() =>
                activePreset === index
                  ? applyFilters({ from: '', to: '' })
                  : applyFilters({ from: preset.from(), to: preset.to() })
              }
              className={cn(
                'rounded-full border px-3 py-1 text-xs transition-colors',
                activePreset === index
                  ? 'border-primary bg-primary text-primary-foreground'
                  : 'border-border text-muted-foreground hover:bg-muted'
              )}
            >
              {preset.label}
            </button>
          ))}
          {(from || to) && (
            <span className="text-xs text-muted-foreground">
              Lọc theo giờ Việt Nam, từ 00:00 ngày bắt đầu đến hết ngày kết thúc.
            </span>
          )}
        </div>
      </form>

      {exportCsv.isError && (
        <p className="text-sm text-destructive">Không xuất được CSV. Bạn hãy thử lại sau.</p>
      )}

      {logs.isLoading ? (
        <TableSkeleton />
      ) : logs.isError ? (
        <ErrorState error={logs.error} onRetry={() => logs.refetch()} />
      ) : !logs.data || logs.data.items.length === 0 ? (
        <EmptyState title="Không có hoạt động" description="Thử thay đổi bộ lọc hoặc từ khoá tìm kiếm." />
      ) : (
        <div className="space-y-4">
          <div className="overflow-hidden rounded-xl border border-border bg-card">
            <div className="max-h-[62vh] overflow-y-auto">
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead className="whitespace-nowrap">Thời điểm</TableHead>
                    <TableHead>Người dùng</TableHead>
                    <TableHead>Hoạt động</TableHead>
                    <TableHead className="hidden md:table-cell">Khu vực</TableHead>
                    <TableHead className="hidden sm:table-cell">Chi tiết</TableHead>
                    <TableHead className="hidden xl:table-cell">IP / thiết bị</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {logs.data.items.map((log) => {
                    const failed = log.status === 'FAILED'
                    return (
                      <TableRow
                        key={log.id}
                        onClick={() => setSelected(log)}
                        className="cursor-pointer"
                        title="Bấm để xem chi tiết"
                      >
                        <TableCell className="whitespace-nowrap text-muted-foreground">
                          {formatDateTime(log.createdAt)}
                        </TableCell>
                        <TableCell>
                          <div className="flex flex-col">
                            <span className="font-medium">{log.email ?? 'Khách vãng lai'}</span>
                            {log.userId && (
                              <span className="font-mono text-[10px] text-muted-foreground">{log.userId}</span>
                            )}
                          </div>
                        </TableCell>
                        <TableCell>
                          {/* Hành động tự sinh: bỏ tiêu đề và badge "Ghi tự động".
                              Cột nhóm tài nguyên đã ghi "Cửa hàng"/"Quản trị" và
                              cột nội dung đã có METHOD /path, nên tiêu đề chỉ
                              lặp lại. Phải chặn riêng chứ không để `??` rơi vào
                              AUDIT_ACTION_LABELS — backend có thể trả actionLabel
                              rỗng (bản deploy cũ chưa có trường này). */}
                          {!isGenericAuditAction(log.action) && (
                            <span className="font-medium">
                              {log.actionLabel ?? AUDIT_ACTION_LABELS[log.action] ?? log.action}
                            </span>
                          )}
                          {/* "Thất bại" nằm ngoài điều kiện trên: log tự sinh bị
                              lỗi (403, 500) thì đây vẫn là thứ admin cần thấy
                              nhất, không được mất. */}
                          {failed && <Badge variant="destructive">Thất bại</Badge>}
                        </TableCell>
                        <TableCell className="hidden md:table-cell">
                          <span className="text-xs text-muted-foreground">
                            {log.resource ? (AUDIT_RESOURCE_LABELS[log.resource] ?? log.resource) : '—'}
                          </span>
                        </TableCell>
                        <TableCell className="hidden sm:table-cell">
                          <div className="flex flex-col gap-0.5">
                            <span className="text-sm" title={log.description ?? ''}>
                              {log.description ?? log.path ?? '—'}
                            </span>
                            {log.method && log.path && log.description && (
                              <span className="font-mono text-[10px] text-muted-foreground" title={log.path}>
                                {log.method} {log.path}
                              </span>
                            )}
                          </div>
                        </TableCell>
                        <TableCell className="hidden xl:table-cell">
                          <div className="flex flex-col gap-0.5">
                            <span className="font-mono text-xs">{log.ip ?? '—'}</span>
                            {log.browser && (
                              <span className="text-[10px] text-muted-foreground">
                                {log.browser}
                                {log.os ? ` · ${log.os}` : ''}
                              </span>
                            )}
                          </div>
                        </TableCell>
                      </TableRow>
                    )
                  })}
                </TableBody>
              </Table>
            </div>
          </div>
          <Pagination
            page={logs.data.page}
            totalPages={logs.data.totalPages}
            totalElements={logs.data.totalElements}
            onPageChange={(nextPage) => applyFilters({ page: String(nextPage) }, true)}
          />
        </div>
      )}

      <AuditLogDetailDialog log={selected} onClose={() => setSelected(null)} />
    </div>
  )
}
