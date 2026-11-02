import { useEffect, useMemo, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { Activity, ExternalLink, Filter, ShieldAlert } from 'lucide-react'
import { auditLogsApi } from '@/api/audit.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { formatDateTime, formatNumber } from '@/lib/format.ts'
import { buttonVariants } from '@/features/shared/ui/button-variants.ts'
import { Badge } from '@/features/shared/ui/Badge.tsx'
import { Dialog } from '@/features/shared/ui/Dialog.tsx'
import { EmptyState } from '@/features/shared/ui/EmptyState.tsx'
import { Pagination } from '@/features/shared/ui/Pagination.tsx'
import { Select } from '@/features/shared/ui/Select.tsx'
import { cn } from '@/lib/utils.ts'
import {
  AUDIT_ACTION_LABELS,
  AUDIT_RESOURCE_LABELS,
  AUDIT_RESOURCES,
  AUDIT_STATUSES,
  isGenericAuditAction,
  type AuditLogResponse,
  type AuditResource,
  type AuditStatus,
} from '@/types/audit.ts'
import { AuditLogDetailDialog } from './AuditLogDetailDialog.tsx'

export interface UserAuditLogDialogProps {
  open: boolean
  onClose: () => void
  user: { id: string; fullName: string; email: string } | null
}

const PAGE_SIZE = 10

/**
 * Hộp thoại nhật ký hoạt động của một tài khoản, mở từ modal hồ sơ ở trang Quản lý
 * người dùng.
 *
 * Cố ý chỉ chứa phần lọc cơ bản (nhóm + kết quả) và bấm dòng để xem chi tiết. Việc
 * tra cứu toàn hệ thống, lọc theo khoảng thời gian và xuất CSV vẫn nằm ở trang
 * `/admin/audit-logs` vì cần URL chia sẻ được; nút ở chân hộp thoại nhảy sang trang đó
 * kèm đúng bộ lọc đang xem.
 */
export function UserAuditLogDialog({ open, onClose, user }: UserAuditLogDialogProps) {
  const [page, setPage] = useState(1)
  const [resource, setResource] = useState<AuditResource | ''>('')
  const [status, setStatus] = useState<AuditStatus | ''>('')
  const [detailLog, setDetailLog] = useState<AuditLogResponse | null>(null)

  // Đóng hộp thoại thì bỏ bộ lọc cũ để lần mở sau không bị kẹt ở trang 5 không có dữ liệu.
  useEffect(() => {
    if (!open) {
      setPage(1)
      setResource('')
      setStatus('')
      setDetailLog(null)
    }
  }, [open])

  // Trang sau cùng bị bỏ trống khi đổi bộ lọc → về trang đầu.
  useEffect(() => {
    setPage(1)
  }, [resource, status])

  const query = useQuery({
    queryKey: queryKeys.userAuditLogs({
      userId: user?.id ?? '',
      resource,
      status,
      page,
      size: PAGE_SIZE,
    }),
    queryFn: () => auditLogsApi.forUser({ userId: user!.id, resource, status, page, size: PAGE_SIZE }),
    enabled: open && Boolean(user?.id),
  })

  const totalPages = query.data?.totalPages ?? 1
  const totalElements = query.data?.totalElements ?? 0
  const hasFilter = Boolean(resource || status)

  // Giữ đúng bộ lọc khi nhảy sang trang nhật ký đầy đủ để hai nơi cho cùng kết quả.
  const fullPageHref = useMemo(() => {
    const params = new URLSearchParams()
    if (user?.email) params.set('query', user.email)
    if (resource) params.set('resource', resource)
    if (status) params.set('status', status)
    return `/admin/audit-logs?${params.toString()}`
  }, [user?.email, resource, status])

  return (
    <>
      <Dialog
        open={open && Boolean(user)}
        onClose={onClose}
        title="Nhật ký hoạt động"
        description={user ? `${user.fullName} · ${user.email}` : undefined}
        className="max-w-3xl"
        footer={
          <>
            <button
              type="button"
              onClick={onClose}
              className={cn(buttonVariants({ variant: 'outline', size: 'sm' }), 'h-9')}
            >
              Đóng
            </button>
            <Link
              to={fullPageHref}
              onClick={onClose}
              className={cn(
                buttonVariants({ size: 'sm' }),
                'h-9 gap-1.5 text-xs font-semibold',
              )}
            >
              Mở trang nhật ký đầy đủ
              <ExternalLink className="h-3.5 w-3.5" />
            </Link>
          </>
        }
      >
        <div className="space-y-3">
          <div className="flex flex-wrap items-center gap-2">
            <span className="flex items-center gap-1.5 text-xs font-semibold text-muted-foreground">
              <Filter className="h-3.5 w-3.5" />
              Lọc
            </span>
            <Select
              value={resource}
              onChange={(event) => setResource(event.target.value as AuditResource | '')}
              aria-label="Lọc theo nhóm tài nguyên"
              wrapperClassName="w-36"
              className="h-8 text-xs"
            >
              <option value="">Mọi nhóm</option>
              {AUDIT_RESOURCES.map((item) => (
                <option key={item.value} value={item.value}>
                  {item.label}
                </option>
              ))}
            </Select>
            <Select
              value={status}
              onChange={(event) => setStatus(event.target.value as AuditStatus | '')}
              aria-label="Lọc theo kết quả"
              wrapperClassName="w-32"
              className="h-8 text-xs"
            >
              <option value="">Mọi kết quả</option>
              {AUDIT_STATUSES.map((item) => (
                <option key={item.value} value={item.value}>
                  {item.label}
                </option>
              ))}
            </Select>
            {hasFilter && (
              <button
                type="button"
                onClick={() => {
                  setResource('')
                  setStatus('')
                }}
                className="h-8 rounded-md px-2 text-xs font-medium text-muted-foreground underline-offset-2 hover:text-foreground hover:underline"
              >
                Xoá lọc
              </button>
            )}
            <span className="ml-auto text-xs text-muted-foreground">
              {query.isFetching && !query.isLoading ? 'Đang tải…' : `${formatNumber(totalElements)} dòng`}
            </span>
          </div>

          {query.isLoading ? (
            <div className="space-y-2">
              <div className="h-14 w-full animate-pulse rounded-xl bg-muted/60" />
              <div className="h-14 w-full animate-pulse rounded-xl bg-muted/60" />
              <div className="h-14 w-full animate-pulse rounded-xl bg-muted/60" />
            </div>
          ) : query.isError ? (
            <p className="rounded-xl border border-border/80 p-3 text-xs text-muted-foreground">
              Không tải được nhật ký hoạt động.
            </p>
          ) : !query.data || query.data.items.length === 0 ? (
            <EmptyState
              icon={Activity}
              title={hasFilter ? 'Không có dòng nào khớp bộ lọc' : 'Chưa có thao tác nào'}
              description={
                hasFilter
                  ? 'Thử bỏ bớt điều kiện lọc hoặc xoá lọc để xem toàn bộ nhật ký.'
                  : 'Tài khoản này chưa có thao tác nào được ghi nhận.'
              }
              className="py-10"
            />
          ) : (
            <ul className="max-h-[45dvh] space-y-1.5 overflow-y-auto pr-0.5">
              {query.data.items.map((log) => {
                // Hành động tự sinh (REQUEST, ACCESS): bỏ tiêu đề tiếng Việt vì
                // nó chỉ lặp lại cột nhóm tài nguyên và METHOD /path. Dòng này
                // để trống thì mô tả ở dưới tự động thành nội dung chính.
                const isGeneric = isGenericAuditAction(log.action)
                return (
                  <li key={log.id}>
                    <button
                      type="button"
                      onClick={() => setDetailLog(log)}
                      className="flex w-full items-start justify-between gap-3 rounded-xl border border-border/60 bg-muted/20 p-2.5 text-left text-xs transition-colors hover:border-primary/50 hover:bg-muted/40 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
                    >
                      <span className="min-w-0 flex-1 space-y-1">
                        <span className="flex flex-wrap items-center gap-1.5">
                          {isGeneric ? (
                            log.method && (
                              <span className="font-mono text-[10px] font-semibold text-sky-700 dark:text-sky-400">
                                {log.method} {log.path}
                              </span>
                            )
                          ) : (
                            <span className="font-semibold text-foreground">
                              {log.actionLabel ?? AUDIT_ACTION_LABELS[log.action] ?? log.action}
                            </span>
                          )}
                          {log.resource && (
                            <span className="rounded bg-muted px-1.5 py-0.5 text-[10px] text-muted-foreground">
                              {AUDIT_RESOURCE_LABELS[log.resource] ?? log.resource}
                            </span>
                          )}
                          {log.status === 'FAILED' && (
                            <Badge variant="destructive">
                              <ShieldAlert className="h-3 w-3" /> Thất bại
                            </Badge>
                          )}
                        </span>
                        <span
                          className={cn(
                            'block break-words',
                            isGeneric
                              ? 'text-xs font-medium text-foreground'
                              : 'text-[11px] text-muted-foreground',
                          )}
                        >
                          {log.description ?? log.path ?? '—'}
                        </span>
                      </span>
                      <span className="shrink-0 space-y-0.5 text-right">
                      <span className="block text-[11px] whitespace-nowrap text-muted-foreground">
                        {formatDateTime(log.createdAt)}
                      </span>
                      {log.browser && (
                        <span className="block text-[10px] whitespace-nowrap text-muted-foreground">
                          {log.browser}
                          {log.device ? ` · ${log.device}` : ''}
                        </span>
                      )}
                      {log.ip && <span className="font-mono text-[10px]">{log.ip}</span>}
                    </span>
                    </button>
                  </li>
                )
              })}
            </ul>
          )}

          {!query.isLoading && !query.isError && totalElements > 0 && (
            <Pagination page={page} totalPages={totalPages} onPageChange={setPage} />
          )}
        </div>
      </Dialog>

      <AuditLogDetailDialog log={detailLog} onClose={() => setDetailLog(null)} />
    </>
  )
}
