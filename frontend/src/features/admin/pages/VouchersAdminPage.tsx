import { useMemo, useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  BarChart3,
  CalendarClock,
  Check,
  Copy,
  CopyPlus,
  Layers,
  Pencil,
  Pin,
  PinOff,
  Plus,
  Power,
  PowerOff,
  RotateCcw,
  Search,
  Ticket,
  Trash2,
  Truck,
  Users,
  X,
} from 'lucide-react'
import { errorMessage } from '@/api/client.ts'
import { vouchersApi } from '@/api/vouchers.ts'
import { useDebounce } from '@/app/hooks/useDebounce.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { AdminButton } from '@/features/admin/ui/AdminButton.tsx'
import { ConfirmDialog } from '@/features/shared/ui/ConfirmDialog.tsx'
import { Dialog } from '@/features/shared/ui/Dialog.tsx'
import { EmptyState } from '@/features/shared/ui/EmptyState.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { ExportCsvButton } from '@/features/shared/ui/ExportCsvButton.tsx'
import { Field } from '@/features/shared/ui/Field.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { PageHeader } from '@/features/shared/ui/PageHeader.tsx'
import { Pagination } from '@/features/shared/ui/Pagination.tsx'
import { Select } from '@/features/shared/ui/Select.tsx'
import { TableSkeleton } from '@/features/shared/ui/Skeleton.tsx'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/features/shared/ui/Table.tsx'
import { formatCompactVnd, formatCurrency, formatDate, formatNumber } from '@/lib/format.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { cn } from '@/lib/utils.ts'
import type { BulkVoucherAction, VoucherListQuery, VoucherResponse, VoucherStatus, VoucherType } from '@/types/voucher.ts'
import { VoucherFormDialog } from './vouchers/VoucherFormDialog.tsx'
import { VoucherSegmentsPanel } from './vouchers/VoucherSegmentsPanel.tsx'
import { VoucherShippingPanel } from './vouchers/VoucherShippingPanel.tsx'
import { VoucherStatsDialog } from './vouchers/VoucherStatsDialog.tsx'
import {
  KpiCard,
  VoucherFlagBadges,
  VoucherProgress,
  VoucherStatusBadge,
  VoucherTypeBadge,
  voucherValueLabel,
} from './vouchers/voucher-admin-ui.tsx'

const PAGE_SIZE = 10

type Tab = 'vouchers' | 'segments' | 'shipping'
type StatusTab = 'ALL' | VoucherStatus

const STATUS_TABS: { label: string; value: StatusTab }[] = [
  { label: 'Tất cả', value: 'ALL' },
  { label: 'Đang chạy', value: 'ACTIVE' },
  { label: 'Chờ bắt đầu', value: 'SCHEDULED' },
  { label: 'Tạm dừng', value: 'PAUSED' },
  { label: 'Hết hạn', value: 'EXPIRED' },
  { label: 'Hết lượt', value: 'EXHAUSTED' },
]

const TYPE_OPTIONS: { value: VoucherType; label: string }[] = [
  { value: 'PERCENT', label: 'Giảm theo %' },
  { value: 'FIXED', label: 'Số tiền cố định' },
  { value: 'FREE_SHIPPING', label: 'Miễn phí vận chuyển' },
  { value: 'TIERED', label: 'Giảm theo bậc' },
  { value: 'BUY_X_GET_Y', label: 'Mua X tặng Y%' },
]

/**
 * Trung tâm khuyến mãi: quản lý mã giảm giá, phân khúc khách hàng và cấu hình vận chuyển.
 * Ba nhóm nằm chung một trang vì chúng dùng chung dữ liệu phục vụ chiến dịch.
 */
export function VouchersAdminPage() {
  const queryClient = useQueryClient()
  const toast = useToast()

  const [tab, setTab] = useState<Tab>('vouchers')
  const [page, setPage] = useState(1)
  const [search, setSearch] = useState('')
  const [statusTab, setStatusTab] = useState<StatusTab>('ALL')
  const [type, setType] = useState<VoucherType | ''>('')
  const [selected, setSelected] = useState<string[]>([])
  const [copiedCode, setCopiedCode] = useState<string | null>(null)

  const [formOpen, setFormOpen] = useState(false)
  const [editing, setEditing] = useState<VoucherResponse | null>(null)
  const [statsFor, setStatsFor] = useState<VoucherResponse | null>(null)
  const [pendingDelete, setPendingDelete] = useState<VoucherResponse | null>(null)
  const [cloning, setCloning] = useState<VoucherResponse | null>(null)

  const debouncedSearch = useDebounce(search, 350)

  const params = useMemo<VoucherListQuery>(
    () => ({
      query: debouncedSearch.trim() || undefined,
      type: type || undefined,
      status: statusTab === 'ALL' ? undefined : statusTab,
      page,
      size: PAGE_SIZE,
    }),
    [debouncedSearch, type, statusTab, page],
  )

  const overview = useQuery({
    queryKey: queryKeys.adminVoucherOverview,
    queryFn: () => vouchersApi.overview(),
    enabled: tab === 'vouchers',
  })

  const vouchers = useQuery({
    queryKey: queryKeys.adminVouchers(params),
    queryFn: () => vouchersApi.search(params),
    enabled: tab === 'vouchers',
  })

  const invalidate = () => queryClient.invalidateQueries({ queryKey: ['vouchers'] })

  const toggleActive = useMutation({
    mutationFn: (voucher: VoucherResponse) =>
      voucher.active ? vouchersApi.deactivate(voucher.id) : vouchersApi.activate(voucher.id),
    onSuccess: (_data, voucher) => {
      toast.success(voucher.active ? `Đã tạm dừng mã ${voucher.code}` : `Đã kích hoạt mã ${voucher.code}`)
      invalidate()
    },
    onError: (error) => toast.error('Không đổi trạng thái được', errorMessage(error)),
  })

  const pinToggle = useMutation({
    mutationFn: (voucher: VoucherResponse) =>
      vouchersApi.setFeatured(voucher.id, {
        featured: !voucher.featured,
        featuredLabel: voucher.featured ? undefined : 'Flash Sale hôm nay',
      }),
    onSuccess: (_data, voucher) => {
      toast.success(
        voucher.featured ? `Đã bỏ ghim mã ${voucher.code}` : `Đã ghim mã ${voucher.code} lên trang chủ`,
      )
      invalidate()
    },
    onError: (error) => toast.error('Không thay đổi được trạng thái ghim', errorMessage(error)),
  })

  const remove = useMutation({
    mutationFn: (id: string) => vouchersApi.remove(id),
    onSuccess: () => {
      toast.success('Đã xoá mã giảm giá')
      setPendingDelete(null)
      invalidate()
    },
    onError: (error) => {
      setPendingDelete(null)
      toast.error('Không xoá được', errorMessage(error))
    },
  })

  const bulk = useMutation({
    mutationFn: (payload: { action: BulkVoucherAction; days?: number }) =>
      vouchersApi.bulk({ ids: selected, ...payload }),
    onSuccess: (result) => {
      toast.success(result.message)
      setSelected([])
      invalidate()
    },
    onError: (error) => toast.error('Không thực hiện được thao tác hàng loạt', errorMessage(error)),
  })

  const items = vouchers.data?.items ?? []
  const pageIds = items.map((voucher) => voucher.id)
  const allSelected = pageIds.length > 0 && pageIds.every((id) => selected.includes(id))

  const handleCopy = (code: string) => {
    void navigator.clipboard.writeText(code)
    setCopiedCode(code)
    toast.success(`Đã sao chép mã ${code}`)
    setTimeout(() => setCopiedCode(null), 2000)
  }

  const resetFilters = () => {
    setSearch('')
    setType('')
    setStatusTab('ALL')
    setPage(1)
  }

  const openCreate = () => {
    setEditing(null)
    setFormOpen(true)
  }

  return (
    <div className="space-y-6">

      <PageHeader
        title="Mã giảm giá"
        description="Quản lý mã giảm giá, phân khúc khách hàng và cấu hình vận chuyển."
        actions={
          tab === 'vouchers' ? (
            <>
              <ExportCsvButton
                filename={`ma-giam-gia-${new Date().toISOString().slice(0, 10)}.csv`}
                headers={[
                  'Mã',
                  'Loại',
                  'Giá trị',
                  'Trạng thái',
                  'Đơn tối thiểu',
                  'Giảm tối đa',
                  'Bắt đầu',
                  'Hết hạn',
                  'Đã dùng',
                  'Giới hạn',
                  'Ngân sách',
                  'Đã chi',
                  'Ưu tiên',
                ]}
                rows={items.map((voucher) => [
                  voucher.code,
                  voucher.type,
                  voucher.value,
                  voucher.status,
                  voucher.minOrder,
                  voucher.maxDiscount ?? '',
                  voucher.startsAt,
                  voucher.expiresAt,
                  voucher.usedCount,
                  voucher.usageLimit ?? '',
                  voucher.budgetAmount ?? '',
                  voucher.spentAmount,
                  voucher.priority,
                ])}
              />
              <AdminButton onClick={openCreate} className="gap-1.5 rounded-xl shadow-sm">
                <Plus className="h-4 w-4" /> Thêm mã giảm giá
              </AdminButton>
            </>
          ) : undefined
        }
      />

      {/* ------------------- Sub-tabs ------------------- */}
      <div className="flex items-center gap-1.5 overflow-x-auto border-b border-border/60 pb-1 no-scrollbar">
        {[
          { value: 'vouchers' as const, label: 'Mã giảm giá', icon: Ticket },
          { value: 'segments' as const, label: 'Phân khúc', icon: Users },
          { value: 'shipping' as const, label: 'Vận chuyển', icon: Truck },
        ].map((item) => {
          const active = tab === item.value
          return (
            <button
              key={item.value}
              type="button"
              onClick={() => setTab(item.value)}
              className={cn(
                'flex cursor-pointer items-center gap-1.5 whitespace-nowrap rounded-xl px-3.5 py-2 text-xs font-medium transition-all duration-200 sm:text-sm',
                active
                  ? 'bg-primary font-semibold text-primary-foreground shadow-xs'
                  : 'text-muted-foreground hover:bg-muted/60 hover:text-foreground',
              )}
            >
              <item.icon className="h-3.5 w-3.5" /> {item.label}
            </button>
          )
        })}
      </div>

      {tab === 'segments' && <VoucherSegmentsPanel />}
      {tab === 'shipping' && <VoucherShippingPanel />}

      {tab === 'vouchers' && (
        <>
          {/* ------------------- KPI ------------------- */}
          {overview.data && (
            <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-3 lg:grid-cols-6">
              <KpiCard label="Tổng mã" value={formatNumber(overview.data.total)} />
              <KpiCard label="Đang chạy" value={formatNumber(overview.data.active)} tone="success" />
              <KpiCard label="Chờ bắt đầu" value={formatNumber(overview.data.scheduled)} />
              <KpiCard label="Tạm dừng" value={formatNumber(overview.data.paused)} tone="warning" />
              <KpiCard label="Hết hạn / hết lượt" value={formatNumber(overview.data.expired + overview.data.exhausted)} />
              <KpiCard
                label="Ngân sách còn"
                value={
                  overview.data.budgetTracked === 0
                    ? '—'
                    : formatCompactVnd(overview.data.budgetRemaining)
                }
                hint={`${formatNumber(overview.data.budgetTracked)} mã có ngân sách`}
                tone={overview.data.budgetRemaining <= 0 ? 'danger' : 'default'}
              />
            </div>
          )}

          {/* ------------------- Bộ lọc ------------------- */}
          <div className="flex flex-col gap-2.5 sm:flex-row sm:flex-wrap sm:items-center">
            <div className="relative w-full min-w-[220px] flex-1">
              <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
              <Input
                value={search}
                onChange={(event) => {
                  setSearch(event.target.value)
                  setPage(1)
                }}
                placeholder="Tìm theo mã (VD: SUMMER10, BOOK2026)…"
                aria-label="Tìm mã giảm giá"
                className="h-10 w-full rounded-xl pl-9 pr-8"
              />
              {search && (
                <button
                  type="button"
                  onClick={() => {
                    setSearch('')
                    setPage(1)
                  }}
                  className="absolute right-2.5 top-1/2 -translate-y-1/2 cursor-pointer p-0.5 text-muted-foreground hover:text-foreground"
                  title="Xoá tìm kiếm"
                >
                  <X className="h-3.5 w-3.5" />
                </button>
              )}
            </div>

            <Select
              value={type}
              onChange={(event) => {
                setType(event.target.value as VoucherType | '')
                setPage(1)
              }}
              aria-label="Loại mã"
              className="h-10 flex-1 rounded-xl text-xs sm:w-48 sm:text-sm"
            >
              <option value="">Mọi hình thức</option>
              {TYPE_OPTIONS.map((option) => (
                <option key={option.value} value={option.value}>
                  {option.label}
                </option>
              ))}
            </Select>

            {(search || type || statusTab !== 'ALL') && (
              <AdminButton
                variant="ghost"
                size="sm"
                onClick={resetFilters}
                className="h-10 rounded-xl px-2.5 text-xs text-muted-foreground hover:text-foreground"
                title="Đặt lại bộ lọc"
              >
                <RotateCcw className="mr-1 h-3.5 w-3.5" /> Reset
              </AdminButton>
            )}
          </div>

          <div className="flex items-center gap-1.5 overflow-x-auto pb-1 no-scrollbar">
            {STATUS_TABS.map((item) => {
              const active = statusTab === item.value
              return (
                <button
                  key={item.value}
                  type="button"
                  onClick={() => {
                    setStatusTab(item.value)
                    setPage(1)
                  }}
                  className={cn(
                    'shrink-0 cursor-pointer whitespace-nowrap rounded-full border px-3 py-1 text-xs font-medium transition-colors',
                    active
                      ? 'border-primary bg-primary/10 text-primary'
                      : 'text-muted-foreground hover:bg-muted/60 hover:text-foreground',
                  )}
                >
                  {item.label}
                </button>
              )
            })}
          </div>

          {/* ------------------- Thanh thao tác hàng loạt ------------------- */}
          {selected.length > 0 && (
            <div className="flex flex-wrap items-center gap-2 rounded-xl border border-primary/30 bg-primary/5 px-3 py-2">
              <span className="text-xs font-semibold">Đã chọn {selected.length} mã</span>
              <div className="flex flex-wrap gap-1.5">
                <AdminButton
                  size="sm"
                  className="h-8 rounded-lg"
                  loading={bulk.isPending}
                  onClick={() => bulk.mutate({ action: 'ACTIVATE' })}
                >
                  Kích hoạt
                </AdminButton>
                <AdminButton
                  size="sm"
                  variant="outline"
                  className="h-8 rounded-lg"
                  onClick={() => bulk.mutate({ action: 'DEACTIVATE' })}
                >
                  Tạm dừng
                </AdminButton>
                <AdminButton
                  size="sm"
                  variant="outline"
                  className="h-8 rounded-lg"
                  onClick={() => bulk.mutate({ action: 'EXTEND', days: 7 })}
                >
                  Gia hạn 7 ngày
                </AdminButton>
              </div>
              <button
                type="button"
                onClick={() => setSelected([])}
                className="ml-auto cursor-pointer text-xs text-muted-foreground hover:text-foreground"
              >
                Bỏ chọn
              </button>
            </div>
          )}

          {/* ------------------- Bảng ------------------- */}
          {vouchers.isLoading ? (
            <TableSkeleton />
          ) : vouchers.isError ? (
            <ErrorState error={vouchers.error} onRetry={() => vouchers.refetch()} />
          ) : items.length === 0 ? (
            <EmptyState
              title="Không tìm thấy mã giảm giá nào"
              description="Thử đổi bộ lọc hoặc tạo một mã mới."
              action={
                <AdminButton onClick={openCreate} className="gap-1.5 rounded-xl">
                  <Plus className="h-4 w-4" /> Thêm mã giảm giá
                </AdminButton>
              }
            />
          ) : (
            <div className="space-y-4">
              <div className="hidden overflow-hidden rounded-2xl border bg-card shadow-2xs md:block">
                <Table>
                  <TableHeader className="bg-muted/40">
                    <TableRow>
                      <TableHead className="w-10">
                        <input
                          type="checkbox"
                          aria-label="Chọn tất cả trang này"
                          checked={allSelected}
                          onChange={(event) =>
                            setSelected((current) =>
                              event.target.checked
                                ? Array.from(new Set([...current, ...pageIds]))
                                : current.filter((id) => !pageIds.includes(id)),
                            )
                          }
                          className="h-4 w-4 rounded border-input text-primary"
                        />
                      </TableHead>
                      <TableHead className="font-bold">Mã</TableHead>
                      <TableHead className="font-bold">Mức chiết khấu</TableHead>
                      <TableHead className="font-bold">Thời hạn</TableHead>
                      <TableHead className="font-bold">Đã dùng</TableHead>
                      <TableHead className="min-w-[150px] font-bold">Ngân sách</TableHead>
                      <TableHead className="font-bold">Trạng thái</TableHead>
                      <TableHead className="text-right font-bold">Thao tác</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {items.map((voucher) => (
                      <TableRow key={voucher.id} className="transition-colors hover:bg-muted/30">
                        <TableCell>
                          <input
                            type="checkbox"
                            aria-label={`Chọn mã ${voucher.code}`}
                            checked={selected.includes(voucher.id)}
                            onChange={(event) =>
                              setSelected((current) =>
                                event.target.checked
                                  ? [...current, voucher.id]
                                  : current.filter((id) => id !== voucher.id),
                              )
                            }
                            className="h-4 w-4 rounded border-input text-primary"
                          />
                        </TableCell>

                        <TableCell>
                          <CopyCodeButton
                            code={voucher.code}
                            copied={copiedCode === voucher.code}
                            onCopy={handleCopy}
                          />
                          <VoucherFlagBadges voucher={voucher} className="mt-1.5" />
                        </TableCell>

                        <TableCell>
                          <div className="flex items-center gap-2">
                            <VoucherTypeBadge type={voucher.type} />
                            <span className="text-sm font-bold text-foreground">
                              {voucherValueLabel(voucher)}
                            </span>
                          </div>
                          <p className="mt-1 text-[11px] text-muted-foreground">
                            Đơn từ {formatCurrency(voucher.minOrder)}
                            {voucher.maxDiscount ? ` · tối đa ${formatCurrency(voucher.maxDiscount)}` : ''}
                          </p>
                        </TableCell>

                        <TableCell className="text-xs text-muted-foreground">
                          <div className="space-y-0.5">
                            <span className="block font-medium text-foreground">
                              {formatDate(voucher.startsAt)}
                            </span>
                            <span className="flex items-center gap-1 text-[11px]">
                              <CalendarClock className="h-3 w-3" /> đến {formatDate(voucher.expiresAt)}
                            </span>
                          </div>
                        </TableCell>

                        <TableCell className="min-w-[130px]">
                          {voucher.usageLimit ? (
                            <VoucherProgress
                              value={voucher.usedCount}
                              max={voucher.usageLimit}
                              label={`${formatNumber(voucher.usedCount)} lượt`}
                              caption={`/ ${formatNumber(voucher.usageLimit)}`}
                            />
                          ) : (
                            <span className="text-xs text-muted-foreground">
                              {formatNumber(voucher.usedCount)} lượt · không giới hạn
                            </span>
                          )}
                          <p className="mt-1 text-[11px] text-muted-foreground">
                            {voucher.perUserLimit} lượt/khách
                          </p>
                        </TableCell>

                        <TableCell className="min-w-[150px]">
                          {voucher.budgetAmount != null ? (
                            <VoucherProgress
                              value={voucher.spentAmount}
                              max={voucher.budgetAmount}
                              label={formatCompactVnd(voucher.spentAmount)}
                              caption={`/ ${formatCompactVnd(voucher.budgetAmount)}`}
                            />
                          ) : (
                            <span className="text-xs text-muted-foreground">Không đặt ngân sách</span>
                          )}
                        </TableCell>

                        <TableCell>
                          <div className="flex flex-col items-start gap-1.5">
                            <VoucherStatusBadge status={voucher.status} />
                            {voucher.featured && <span className="text-[10px] text-amber-600">Ghim trang chủ</span>}
                          </div>
                        </TableCell>

                        <TableCell className="text-right">
                          <RowActions
                            voucher={voucher}
                            onToggleActive={() => toggleActive.mutate(voucher)}
                            onPin={() => pinToggle.mutate(voucher)}
                            onStats={() => setStatsFor(voucher)}
                            onEdit={() => {
                              setEditing(voucher)
                              setFormOpen(true)
                            }}
                            onClone={() => setCloning(voucher)}
                            onDelete={() => setPendingDelete(voucher)}
                          />
                        </TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              </div>

              {/* ------------------- Mobile ------------------- */}
              <div className="divide-y overflow-hidden rounded-2xl border bg-card shadow-2xs md:hidden">
                {items.map((voucher) => (
                  <div key={voucher.id} className="space-y-2.5 p-4">
                    <div className="flex items-start justify-between gap-2">
                      <CopyCodeButton
                        code={voucher.code}
                        copied={copiedCode === voucher.code}
                        onCopy={handleCopy}
                      />
                      <VoucherStatusBadge status={voucher.status} />
                    </div>
                    <div className="flex items-center justify-between text-xs">
                      <span className="flex items-center gap-1.5">
                        <VoucherTypeBadge type={voucher.type} />
                        <strong>{voucherValueLabel(voucher)}</strong>
                      </span>
                      <span className="text-muted-foreground">
                        {formatNumber(voucher.usedCount)}
                        {voucher.usageLimit ? `/${formatNumber(voucher.usageLimit)}` : ''} lượt
                      </span>
                    </div>
                    {voucher.budgetAmount != null && (
                      <VoucherProgress
                        value={voucher.spentAmount}
                        max={voucher.budgetAmount}
                        label={formatCompactVnd(voucher.spentAmount)}
                        caption={`/ ${formatCompactVnd(voucher.budgetAmount)}`}
                      />
                    )}
                    <VoucherFlagBadges voucher={voucher} />
                    <div className="flex items-center justify-between border-t border-border/50 pt-2 text-[11px] text-muted-foreground">
                      <span>HSD: {formatDate(voucher.expiresAt)}</span>
                      <div className="flex gap-1">
                        <AdminButton
                          variant="ghost"
                          size="sm"
                          className="h-7 px-2"
                          onClick={() => setStatsFor(voucher)}
                        >
                          Số liệu
                        </AdminButton>
                        <AdminButton
                          variant="ghost"
                          size="sm"
                          className="h-7 px-2"
                          onClick={() => {
                            setEditing(voucher)
                            setFormOpen(true)
                          }}
                        >
                          Sửa
                        </AdminButton>
                      </div>
                    </div>
                  </div>
                ))}
              </div>

              {vouchers.data && (
                <Pagination
                  page={vouchers.data.page}
                  totalPages={vouchers.data.totalPages}
                  totalElements={vouchers.data.totalElements}
                  onPageChange={setPage}
                />
              )}
            </div>
          )}
        </>
      )}

      <VoucherFormDialog
        open={formOpen}
        editing={editing}
        onClose={() => {
          setFormOpen(false)
          setEditing(null)
        }}
      />

      {statsFor && <VoucherStatsDialog voucher={statsFor} onClose={() => setStatsFor(null)} />}

      <CloneDialog voucher={cloning} onClose={() => setCloning(null)} />

      <ConfirmDialog
        open={pendingDelete != null}
        title={`Xoá mã ${pendingDelete?.code}?`}
        description="Mã giảm giá sẽ bị xoá vĩnh viễn khỏi hệ thống."
        confirmLabel="Xác nhận xoá"
        destructive
        loading={remove.isPending}
        onConfirm={() => pendingDelete && remove.mutate(pendingDelete.id)}
        onClose={() => setPendingDelete(null)}
      />
    </div>
  )
}

/* ------------------------------------------------------------------ */

function CopyCodeButton({
  code,
  copied,
  onCopy,
}: {
  code: string
  copied: boolean
  onCopy: (code: string) => void
}) {
  return (
    <button
      type="button"
      onClick={() => onCopy(code)}
      title="Bấm để sao chép mã"
      className="group flex cursor-pointer items-center gap-1.5 rounded-lg border border-border/80 bg-muted/40 px-2.5 py-1 font-mono text-xs font-bold transition-colors hover:border-primary/40 hover:bg-primary/10 hover:text-primary"
    >
      {copied ? (
        <Check className="h-3 w-3 text-emerald-600" />
      ) : (
        <Copy className="h-3 w-3 text-muted-foreground group-hover:text-primary" />
      )}
      <span>{code}</span>
    </button>
  )
}

function RowActions({
  voucher,
  onToggleActive,
  onPin,
  onStats,
  onEdit,
  onClone,
  onDelete,
}: {
  voucher: VoucherResponse
  onToggleActive: () => void
  onPin: () => void
  onStats: () => void
  onEdit: () => void
  onClone: () => void
  onDelete: () => void
}) {
  const pinDisabled = voucher.status !== 'ACTIVE'

  return (
    <div className="flex items-center justify-end gap-1">
      <AdminButton
        variant="ghost"
        size="icon"
        aria-label={voucher.active ? 'Tạm dừng mã' : 'Kích hoạt mã'}
        title={voucher.active ? 'Tạm dừng (khoá) mã' : 'Kích hoạt mã'}
        className="h-8 w-8 rounded-lg"
        onClick={onToggleActive}
      >
        {voucher.active ? (
          <PowerOff className="h-4 w-4" />
        ) : (
          <Power className="h-4 w-4 text-emerald-600" />
        )}
      </AdminButton>
      <AdminButton
        variant="ghost"
        size="icon"
        aria-label={voucher.featured ? 'Bỏ ghim' : 'Ghim lên trang chủ'}
        title={
          pinDisabled
            ? 'Chỉ ghim được mã đang chạy'
            : voucher.featured
              ? 'Bỏ ghim khỏi trang chủ'
              : 'Ghim lên Flash Sale trang chủ'
        }
        disabled={pinDisabled}
        className="h-8 w-8 rounded-lg"
        onClick={onPin}
      >
        {voucher.featured ? <PinOff className="h-4 w-4 text-amber-500" /> : <Pin className="h-4 w-4 text-muted-foreground" />}
      </AdminButton>
      <AdminButton
        variant="ghost"
        size="icon"
        aria-label="Xem số liệu"
        title="Số liệu sử dụng"
        className="h-8 w-8 rounded-lg"
        onClick={onStats}
      >
        <BarChart3 className="h-4 w-4 text-blue-600" />
      </AdminButton>
      <AdminButton
        variant="ghost"
        size="icon"
        aria-label="Nhân bản mã"
        title="Nhân bản thành chiến dịch mới"
        className="h-8 w-8 rounded-lg"
        onClick={onClone}
      >
        <CopyPlus className="h-4 w-4" />
      </AdminButton>
      <AdminButton
        variant="ghost"
        size="icon"
        aria-label="Sửa mã"
        title="Chỉnh sửa mã"
        className="h-8 w-8 rounded-lg"
        onClick={onEdit}
      >
        <Pencil className="h-4 w-4" />
      </AdminButton>
      <AdminButton
        variant="ghost"
        size="icon"
        aria-label="Xoá mã"
        title={voucher.usedCount > 0 ? 'Không xoá được mã đã sử dụng' : 'Xoá mã'}
        disabled={voucher.usedCount > 0}
        className="h-8 w-8 rounded-lg text-destructive hover:bg-destructive/10"
        onClick={onDelete}
      >
        <Trash2 className="h-4 w-4" />
      </AdminButton>
    </div>
  )
}

/** Nhân bản mã: mã gốc không đổi được nên chỉ hỏi mã mới (bỏ trống thì backend tự sinh hậu tố). */
function CloneDialog({ voucher, onClose }: { voucher: VoucherResponse | null; onClose: () => void }) {
  const toast = useToast()
  const queryClient = useQueryClient()
  const [code, setCode] = useState('')
  const [error, setError] = useState<string>()

  const clone = useMutation({
    mutationFn: (newCode: string) => vouchersApi.clone(voucher!.id, newCode || undefined),
    onSuccess: () => {
      toast.success(`Đã nhân bản mã ${voucher?.code}`)
      setCode('')
      setError(undefined)
      void queryClient.invalidateQueries({ queryKey: ['vouchers'] })
      onClose()
    },
    onError: (err) => toast.error('Không nhân bản được', errorMessage(err)),
  })

  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    const trimmed = code.trim().toUpperCase()
    if (trimmed && !/^[A-Za-z0-9_-]{2,50}$/.test(trimmed)) {
      setError('Mã chỉ gồm chữ/số/‑/_ , 2–50 ký tự')
      return
    }
    if (trimmed === voucher?.code) {
      setError('Mã mới phải khác mã gốc')
      return
    }
    setError(undefined)
    clone.mutate(trimmed)
  }

  return (
    <Dialog
      open={Boolean(voucher)}
      onClose={onClose}
      title={`Nhân bản mã ${voucher?.code ?? ''}`}
      description="Tạo bản sao của toàn bộ cấu hình (giảm, phạm vi, phân khúc) để chỉnh sửa cho chiến dịch mới."
    >
      <form onSubmit={onSubmit} className="space-y-3.5">
        <div className="flex items-center gap-2 rounded-lg border bg-muted/40 px-3 py-2 text-xs text-muted-foreground">
          <Layers className="h-4 w-4" />
          Bản sao bắt đầu ở trạng thái <strong className="text-foreground">tạm dừng</strong> để bạn kiểm tra lại
          trước khi kích hoạt.
        </div>
        <Field
          label="Mã mới"
          htmlFor="clone-code"
          error={error}
          hint="Bỏ trống để hệ thống tự sinh (ví dụ SUMMER10-2)"
        >
          <Input
            id="clone-code"
            value={code}
            onChange={(event) => setCode(event.target.value.toUpperCase())}
            placeholder="SUMMER10-V2"
            className="h-10 rounded-xl font-mono uppercase"
          />
        </Field>
        <div className="flex justify-end gap-2 border-t pt-3">
          <AdminButton variant="ghost" onClick={onClose} className="rounded-xl">
            Huỷ
          </AdminButton>
          <AdminButton type="submit" loading={clone.isPending} className="rounded-xl px-4 font-semibold">
            Nhân bản
          </AdminButton>
        </div>
      </form>
    </Dialog>
  )
}