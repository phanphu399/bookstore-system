import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { ArrowUpRight, FileJson, Globe, MonitorSmartphone, User } from 'lucide-react'
import { Dialog } from '@/features/shared/ui/Dialog.tsx'
import { Badge } from '@/features/shared/ui/Badge.tsx'
import { buttonVariants } from '@/features/shared/ui/button-variants.ts'
import { formatDateTime } from '@/lib/format.ts'
import { cn } from '@/lib/utils.ts'
import { AUDIT_ACTION_LABELS, AUDIT_RESOURCE_LABELS, isGenericAuditAction, type AuditLogResponse } from '@/types/audit.ts'

/**
 * Đường dẫn mở thẳng bản ghi gốc. Chỉ những route thật sự tồn tại trong router:
 * đơn hàng có trang chi tiết, còn sách/voucher chỉ có trang danh sách nên mở kèm
 * từ khoá tìm kiếm để admin thấy đúng bản ghi ngay.
 */
const TARGET_LINKS: Record<string, { to: (id: string) => string; label: string }> = {
  ORDER: { to: (id) => `/admin/orders/${id}`, label: 'Mở đơn hàng' },
  BOOK: { to: () => '/admin/books', label: 'Mở danh sách sách' },
  VOUCHER: { to: () => '/admin/vouchers', label: 'Mở danh sách voucher' },
  CATEGORY: { to: () => '/admin/categories', label: 'Mở danh mục' },
  AUTHOR: { to: () => '/admin/authors', label: 'Mở tác giả' },
  PUBLISHER: { to: () => '/admin/publishers', label: 'Mở nhà xuất bản' },
}

function Field({ label, value }: { label: string; value: ReactNode }) {
  return (
    <div className="space-y-0.5">
      <p className="text-[11px] font-medium uppercase tracking-wide text-muted-foreground">{label}</p>
      <div className="text-sm break-words">{value}</div>
    </div>
  )
}

function DialogLink({ to, children }: { to: string; children: ReactNode }) {
  return (
    <Link to={to} className={cn(buttonVariants({ variant: 'outline', size: 'sm' }))}>
      {children}
      <ArrowUpRight className="ml-1.5 h-3.5 w-3.5" />
    </Link>
  )
}

/**
 * Chi tiết một dòng nhật ký hoạt động: mô tả, metadata, user-agent, request-id và
 * liên kết mở thẳng bản ghi gốc. Bảng chính cố tình gọn nên phần tra cứu kỹ
 * (đối chiếu với log máy chủ theo request-id) nằm ở đây.
 */
export function AuditLogDetailDialog({ log, onClose }: { log: AuditLogResponse | null; onClose: () => void }) {
  if (!log) return null

  const failed = log.status === 'FAILED'
  const target = log.targetId ? TARGET_LINKS[log.targetType ?? ''] : undefined

  return (
    <Dialog open onClose={onClose} title="Chi tiết hoạt động">
      <div className="space-y-4 pt-1">
        <div className="space-y-1.5 rounded-2xl border border-border/70 bg-muted/20 p-4">
          <div className="flex flex-wrap items-center gap-2">
            <span className="text-base font-semibold text-foreground">
              {isGenericAuditAction(log.action) ? (
                log.method ? (
                  <span className="font-mono text-sm font-semibold text-sky-700 dark:text-sky-400">
                    {log.method} {log.path}
                  </span>
                ) : (
                  // Hành động ghi log tự động mà không có METHOD thì không hiện nhãn
                  // "Cửa hàng"/"Truy cập cửa hàng": nhãn đó chỉ chỉ tên tài nguyên,
                  // đọc lên là tưởng admin vừa thao tác trên tài nguyên đó.
                  <span className="text-sm text-muted-foreground">Yêu cầu tự động</span>
                )
              ) : (
                (log.actionLabel ?? AUDIT_ACTION_LABELS[log.action] ?? log.action)
              )}
            </span>
            {/* Chỉ còn "Thất bại". Badge "Ghi tự động" bị bỏ vì tiêu đề phía trên
                đã là METHOD /path — nhãn chung chỉ lặp lại. */}
            {failed && <Badge variant="destructive">Thất bại</Badge>}
            {log.resource && (
              <span className="rounded-full bg-muted px-2 py-0.5 text-[11px] text-muted-foreground">
                {AUDIT_RESOURCE_LABELS[log.resource] ?? log.resource}
              </span>
            )}
          </div>
          <p className={cn('text-sm', failed ? 'font-medium text-destructive' : 'font-medium text-foreground')}>
            {log.description ?? '—'}
          </p>
          <p className="font-mono text-xs text-muted-foreground">{formatDateTime(log.createdAt)}</p>
        </div>

        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <Field
            label="Người thực hiện"
            value={
              <span className="flex flex-wrap items-center gap-2">
                <User className="h-3.5 w-3.5 text-muted-foreground" />
                {log.email ? (
                  <span className="font-medium text-violet-700 dark:text-violet-400">{log.email}</span>
                ) : (
                  <span className="italic text-muted-foreground">Khách vãng lai</span>
                )}
                {log.userId && (
                  <span className="font-mono text-[11px] text-muted-foreground">{log.userId}</span>
                )}
              </span>
            }
          />
          <Field
            label="Địa chỉ IP"
            value={
              <span className="flex flex-wrap items-center gap-2">
                <Globe className="h-3.5 w-3.5 text-muted-foreground" />
                <span className="font-mono text-sm">{log.ip ?? '—'}</span>
              </span>
            }
          />
          <Field
            label="Yêu cầu"
            value={
              log.method || log.path ? (
                <span className="font-mono text-xs font-medium text-sky-700 dark:text-sky-400">
                  {log.method ?? '—'} {log.path ?? ''}
                </span>
              ) : (
                '—'
              )
            }
          />
          <Field
            label="Request ID"
            value={
              log.requestId ? (
                <span className="font-mono text-xs text-indigo-700 dark:text-indigo-400">
                  {log.requestId}
                </span>
              ) : (
                '—'
              )
            }
          />
        </div>

        <Field
          label="Máy / trình duyệt"
          value={
<span className="flex items-start gap-2 text-sm">
                <MonitorSmartphone className="mt-0.5 h-3.5 w-3.5 shrink-0 text-muted-foreground" />
                <span className="flex flex-wrap items-center gap-x-2 gap-y-1">
                  <span className="font-medium text-emerald-700 dark:text-emerald-400">
                    {log.browser ?? 'Trình duyệt không rõ'}
                  </span>
                  <span className="text-muted-foreground">{log.os ?? 'Hệ điều hành không rõ'}</span>
                  {log.device && (
                    <span className="rounded-full bg-muted px-2 py-0.5 text-[11px] text-muted-foreground">
                      {log.device}
                    </span>
                  )}
                </span>
              </span>
          }
        />

        <Field
          label="User-Agent gốc"
          value={
            <span className="flex items-start gap-2 text-xs text-muted-foreground">
              <code className="break-all rounded-lg bg-muted/60 px-2 py-1 font-mono text-[11px]">
                {log.userAgent ?? '—'}
              </code>
            </span>
          }
        />

        <Field
          label="Chi tiết kỹ thuật"
          value={
            log.metadata ? (
              <span className="flex items-start gap-2">
                <FileJson className="mt-0.5 h-3.5 w-3.5 shrink-0 text-muted-foreground" />
                <code className="break-all rounded-lg bg-muted/60 px-2 py-1 font-mono text-[11px]">
                  {log.metadata}
                </code>
              </span>
            ) : (
              '—'
            )
          }
        />

        <div className="flex flex-wrap gap-2 border-t border-border/60 pt-3">
          {target && log.targetId && <DialogLink to={target.to(log.targetId)}>{target.label}</DialogLink>}
          {log.requestId && (
            <DialogLink to={`/admin/audit-logs?query=${encodeURIComponent(log.requestId)}`}>
              Tìm log cùng request
            </DialogLink>
          )}
        </div>
      </div>
    </Dialog>
  )
}
