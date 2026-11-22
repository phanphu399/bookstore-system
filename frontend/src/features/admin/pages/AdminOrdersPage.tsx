import { useState, useEffect } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  CheckCircle2,
  ChevronRight,
  Clock,
  CreditCard,
  Filter,
  PackageCheck,
  Package,
  QrCode,
  RotateCcw,
  Search,
  ShoppingBag,
  Truck,
  User,
  X,
  XCircle,
} from 'lucide-react'
import { ordersApi } from '@/api/orders.ts'
import { errorMessage } from '@/api/client.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { formatCurrency, formatDateTime } from '@/lib/format.ts'
import type { OrderStatus, OrderResponse, PaymentMethod } from '@/types/commerce.ts'
import { useDebounce } from '@/app/hooks/useDebounce.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { AdminButton } from '@/features/admin/ui/AdminButton.tsx'
import { Dialog } from '@/features/shared/ui/Dialog.tsx'
import { ConfirmDialog } from '@/features/shared/ui/ConfirmDialog.tsx'
import { CopyButton } from '@/features/shared/ui/CopyButton.tsx'
import { ExportCsvButton } from '@/features/shared/ui/ExportCsvButton.tsx'
import { SacombankPaymentCard } from '@/features/orders/components/SacombankPaymentCard.tsx'
import { EmptyState } from '@/features/shared/ui/EmptyState.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { ImageWithFallback } from '@/features/shared/ui/ImageWithFallback.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { PageHeader } from '@/features/shared/ui/PageHeader.tsx'
import { Pagination } from '@/features/shared/ui/Pagination.tsx'
import { Select } from '@/features/shared/ui/Select.tsx'
import { TableSkeleton } from '@/features/shared/ui/Skeleton.tsx'
import { StatusBadge } from '@/features/shared/ui/StatusBadge.tsx'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/features/shared/ui/Table.tsx'
import { buttonVariants } from '@/features/shared/ui/button-variants.ts'
import { cn } from '@/lib/utils.ts'

const PAGE_SIZE = 10

interface StatusTabItem {
  label: string
  value: OrderStatus | ''
  icon: typeof ShoppingBag
}

const STATUS_TABS: StatusTabItem[] = [
  { label: 'Tất cả đơn', value: '', icon: ShoppingBag },
  { label: 'Chờ xác nhận', value: 'PENDING', icon: Clock },
  { label: 'Đã xác nhận', value: 'CONFIRMED', icon: CheckCircle2 },
  { label: 'Đang giao hàng', value: 'SHIPPING', icon: Truck },
  { label: 'Đã giao thành công', value: 'DELIVERED', icon: PackageCheck },
  { label: 'Đã huỷ', value: 'CANCELLED', icon: XCircle },
]

/**
 * Quản lý đơn hàng (Admin) — Chuẩn SaaS E-Commerce 2026:
 * - Hệ thống Status Filter Tabs ngang trực quan gắn liền quy trình xử lý đơn.
 * - Thanh công cụ tìm kiếm tức thời (Debounce) và bộ lọc phương thức thanh toán.
 * - Xem nhanh thumbnail sách trong kiện hàng giúp nhân viên nhận diện đơn lập tức.
 * - Thao tác hàng loạt (Bulk Confirmation): duyệt nhanh nhiều đơn cùng lúc.
 * - Tích hợp xem nhanh mã VietQR Sacombank dạng Popup Dialog.
 */
export function AdminOrdersPage() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const [searchParams, setSearchParams] = useSearchParams()

  const [page, setPage] = useState(() => Number(searchParams.get('page')) || 1)
  const [search, setSearch] = useState(() => searchParams.get('query') || searchParams.get('q') || '')
  const [userIdFilter, setUserIdFilter] = useState(() => searchParams.get('userId') || '')
  const [customerName, setCustomerName] = useState(() => searchParams.get('customerName') || '')
  const [status, setStatus] = useState<OrderStatus | ''>(() => {
    const fromUrl = searchParams.get('status')
    return STATUS_TABS.some((t) => t.value === fromUrl) ? (fromUrl as OrderStatus | '') : ''
  })
  const [paymentFilter, setPaymentFilter] = useState<PaymentMethod | ''>('')
  const [selectedIds, setSelectedIds] = useState<string[]>([])
  const [cancelTargetId, setCancelTargetId] = useState<string | null>(null)
  const [qrModalOrder, setQrModalOrder] = useState<OrderResponse | null>(null)
  const [bulkCancelOpen, setBulkCancelOpen] = useState(false)

  const debouncedSearch = useDebounce(search, 350)

  // Đồng bộ khi URL thay đổi (ví dụ điều hướng từ trang Quản lý người dùng)
  useEffect(() => {
    const uid = searchParams.get('userId') || ''
    setUserIdFilter(uid)
    const cName = searchParams.get('customerName') || ''
    setCustomerName(cName)
    const q = searchParams.get('query') || searchParams.get('q') || ''
    if (q) setSearch(q)
  }, [searchParams])

  const clearUserFilter = () => {
    setUserIdFilter('')
    setCustomerName('')
    setPage(1)
    const nextParams = new URLSearchParams(searchParams)
    nextParams.delete('userId')
    nextParams.delete('customerName')
    setSearchParams(nextParams)
  }

  // Đồng bộ URL params khi status / page thay đổi
  const handleStatusChange = (newStatus: OrderStatus | '') => {
    setStatus(newStatus)
    setPage(1)
    setSelectedIds([])
    const nextParams: Record<string, string> = { page: '1' }
    if (newStatus) nextParams.status = newStatus
    if (userIdFilter) nextParams.userId = userIdFilter
    if (customerName) nextParams.customerName = customerName
    setSearchParams(nextParams)
  }

  const handlePageChange = (newPage: number) => {
    setPage(newPage)
    setSelectedIds([])
    const nextParams: Record<string, string> = { page: String(newPage) }
    if (status) nextParams.status = status
    if (userIdFilter) nextParams.userId = userIdFilter
    if (customerName) nextParams.customerName = customerName
    setSearchParams(nextParams)
  }

  const params = {
    userId: userIdFilter || undefined,
    query: debouncedSearch.trim() || undefined,
    status: status || undefined,
    page,
    size: PAGE_SIZE,
  }

  const orders = useQuery({
    queryKey: queryKeys.adminOrders(params),
    queryFn: () => ordersApi.listAll(params),
  })

  // Cập nhật trạng thái đơn lẻ
  const updateStatus = useMutation({
    mutationFn: ({ id, nextStatus }: { id: string; nextStatus: OrderStatus }) =>
      ordersApi.updateStatus(id, nextStatus),
    onSuccess: (updated) => {
      toast.success(`Đã cập nhật đơn #${updated.orderNumber}`)
      void queryClient.invalidateQueries({ queryKey: ['orders', 'admin'] })
      void queryClient.invalidateQueries({ queryKey: ['admin', 'dashboard'] })
    },
    onError: (error) => toast.error('Không thể cập nhật trạng thái', errorMessage(error)),
  })

  // Đổi trạng thái hàng loạt: MỘT request cho cả lô. Backend trả kết quả từng đơn
  // kèm lý do, nên hiển thị được đơn nào bị bỏ qua thay vì chỉ đếm số lỗi.
  const bulkStatus = useMutation({
    mutationFn: ({ ids, nextStatus }: { ids: string[]; nextStatus: OrderStatus }) =>
      ordersApi.batchUpdateStatus({ ids, status: nextStatus }),
    onSuccess: (result) => {
      if (result.failed === 0) {
        toast.success(result.message)
      } else {
        toast.error(
          result.message,
          result.items
            .filter((item) => !item.updated)
            .map((item) => `${item.orderNumber ?? 'Đơn'}: ${item.reason ?? 'không chuyển được'}`)
            .join(' · '),
        )
      }
      void queryClient.invalidateQueries({ queryKey: ['orders', 'admin'] })
      void queryClient.invalidateQueries({ queryKey: ['admin', 'dashboard'] })
      setSelectedIds([])
    },
    onError: (error) => toast.error('Không thể đổi trạng thái hàng loạt', errorMessage(error)),
  })

  // Huỷ đơn
  const handleCancelOrder = (id: string) => {
    updateStatus.mutate(
      { id, nextStatus: 'CANCELLED' },
      {
        onSettled: () => setCancelTargetId(null),
      },
    )
  }

  // Danh sách đơn hàng sau khi lọc thêm phía client (theo phương thức thanh toán)
  const rawItems = orders.data?.items ?? []
  const displayedItems = paymentFilter
    ? rawItems.filter((o) => o.paymentMethod === paymentFilter)
    : rawItems

  // Thao tác chọn nhiều (Bulk Selection)
  const allCurrentIds = displayedItems.map((o) => o.id)
  const allSelected = allCurrentIds.length > 0 && allCurrentIds.every((id) => selectedIds.includes(id))

  const toggleSelectAll = () => {
    if (allSelected) {
      setSelectedIds([])
    } else {
      setSelectedIds(allCurrentIds)
    }
  }

  const toggleSelectOne = (id: string) => {
    setSelectedIds((prev) =>
      prev.includes(id) ? prev.filter((item) => item !== id) : [...prev, id],
    )
  }

  // Thực hiện duyệt hàng loạt
  const handleBulkAdvance = (targetNextStatus: OrderStatus) => {
    if (selectedIds.length === 0) return
    bulkStatus.mutate({ ids: selectedIds, nextStatus: targetNextStatus })
  }

  const bulkPending = bulkStatus.isPending

  // Xác định số lượng đơn được chọn theo từng trạng thái để hiển thị action phù hợp
  const selectedOrders = rawItems.filter((o) => selectedIds.includes(o.id))
  const selectedPendingCount = selectedOrders.filter((o) => o.status === 'PENDING').length
  const selectedConfirmedCount = selectedOrders.filter((o) => o.status === 'CONFIRMED').length

  return (
    <div className="space-y-6">

      <PageHeader
        title="Đơn hàng"
        description="Theo dõi quy trình đặt hàng, đóng gói giao vận và phê duyệt trạng thái tuần tự chuẩn xác."
        actions={
          <ExportCsvButton
            filename={`don-hang-${new Date().toISOString().slice(0, 10)}.csv`}
            headers={['Mã đơn', 'Người nhận', 'SĐT', 'Địa chỉ', 'Tổng tiền', 'Trạng thái', 'Thanh toán', 'Ngày đặt']}
            rows={displayedItems.map((o) => [
              o.orderNumber,
              o.shippingName,
              o.shippingPhone,
              o.shippingAddress,
              o.totalAmount,
              o.status,
              o.paymentMethod,
              o.createdAt,
            ])}
          />
        }
      />

      {/* 1. Dải Tabs trạng thái chuẩn E-commerce */}
      <div className="flex items-center gap-1.5 overflow-x-auto pb-1 no-scrollbar border-b border-border/60">
        {STATUS_TABS.map((tab) => {
          const active = status === tab.value
          const Icon = tab.icon
          return (
            <button
              key={tab.value}
              type="button"
              onClick={() => handleStatusChange(tab.value)}
              className={cn(
                'flex items-center gap-2 px-3.5 py-2 text-xs sm:text-sm font-medium rounded-xl whitespace-nowrap transition-all duration-200 cursor-pointer',
                active
                  ? 'bg-primary text-primary-foreground font-semibold shadow-xs'
                  : 'text-muted-foreground hover:text-foreground hover:bg-muted/60',
              )}
            >
              <Icon className="h-4 w-4 shrink-0" />
              <span>{tab.label}</span>
            </button>
          )
        })}
      </div>

      {/* Thông báo đang lọc theo khách hàng */}
      {userIdFilter && (
        <div className="flex items-center gap-2.5 rounded-xl border border-primary/30 bg-primary/5 px-4 py-2.5 text-xs text-foreground">
          <User className="h-4 w-4 text-primary shrink-0" />
          <span className="text-muted-foreground">Đang lọc đơn hàng của khách:</span>
          <span className="font-bold text-foreground">
            {customerName ? `${customerName} (${userIdFilter.slice(0, 8)}…)` : userIdFilter}
          </span>
          <AdminButton
            variant="ghost"
            size="sm"
            onClick={clearUserFilter}
            className="ml-auto h-7 px-2.5 text-destructive hover:bg-destructive/10 text-xs font-medium"
          >
            <X className="h-3.5 w-3.5 mr-1" /> Xoá bộ lọc khách
          </AdminButton>
        </div>
      )}

      {/* 2. Thanh tìm kiếm và bộ lọc phương thức */}
      <div className="flex flex-col sm:flex-row flex-wrap items-center gap-3">
        <div className="relative flex-1 min-w-[240px] w-full">
          <Search
            className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground"
            aria-hidden="true"
          />
          <Input
            value={search}
            onChange={(event) => {
              setSearch(event.target.value)
              setPage(1)
            }}
            placeholder="Tìm theo mã đơn (#OD...), họ tên, số điện thoại..."
            className="pl-9 pr-8 h-10 rounded-xl w-full"
            aria-label="Tìm đơn hàng"
          />
          {search && (
            <button
              type="button"
              onClick={() => {
                setSearch('')
                setPage(1)
              }}
              className="absolute right-2.5 top-1/2 -translate-y-1/2 text-muted-foreground hover:text-foreground p-0.5"
              title="Xoá tìm kiếm"
            >
              <X className="h-3.5 w-3.5" />
            </button>
          )}
        </div>

        <div className="flex items-center gap-2 w-full sm:w-auto">
          <Filter className="h-4 w-4 text-muted-foreground hidden sm:inline shrink-0" />
          <Select
            value={paymentFilter}
            onChange={(e) => setPaymentFilter(e.target.value as PaymentMethod | '')}
            className="h-10 rounded-xl text-xs sm:text-sm flex-1 sm:w-48"
            aria-label="Lọc theo phương thức thanh toán"
          >
            <option value="">Tất cả thanh toán</option>
            <option value="COD">Thanh toán khi nhận (COD)</option>
            <option value="BANK_TRANSFER">Chuyển khoản VietQR</option>
          </Select>

          {(search || paymentFilter || status) && (
            <AdminButton
              variant="ghost"
              size="sm"
              onClick={() => {
                setSearch('')
                setPaymentFilter('')
                handleStatusChange('')
              }}
              className="h-10 px-2.5 text-xs text-muted-foreground hover:text-foreground"
              title="Đặt lại bộ lọc"
            >
              <RotateCcw className="h-3.5 w-3.5 mr-1" />
              Reset
            </AdminButton>
          )}
        </div>
      </div>

      {/* 3. Thanh tác vụ hàng loạt (Bulk Actions Toolbar) */}
      {selectedIds.length > 0 && (
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 rounded-2xl border border-primary/30 bg-primary/5 p-4 shadow-xs animate-in fade-in-50 duration-200">
          <div className="flex items-center gap-2">
            <span className="flex h-6 w-6 items-center justify-center rounded-full bg-primary text-xs font-bold text-primary-foreground">
              {selectedIds.length}
            </span>
            <span className="text-sm font-semibold text-foreground">
              Đơn hàng đã được chọn
            </span>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            {selectedPendingCount > 0 && (
              <AdminButton
                size="sm"
                variant="default"
                loading={bulkPending}
                onClick={() => handleBulkAdvance('CONFIRMED')}
                className="gap-1.5 text-xs font-medium rounded-lg"
              >
                <CheckCircle2 className="h-3.5 w-3.5" />
                Xác nhận {selectedPendingCount} đơn chờ
              </AdminButton>
            )}

            {selectedConfirmedCount > 0 && (
              <AdminButton
                size="sm"
                variant="secondary"
                loading={bulkPending}
                onClick={() => handleBulkAdvance('SHIPPING')}
                className="gap-1.5 border border-border text-xs font-medium rounded-lg"
              >
                <Truck className="h-3.5 w-3.5" />
                Giao {selectedConfirmedCount} đơn đã xác nhận
              </AdminButton>
            )}

            {(selectedPendingCount > 0 || selectedConfirmedCount > 0) && (
              <AdminButton
                size="sm"
                variant="outline"
                loading={bulkPending}
                onClick={() => setBulkCancelOpen(true)}
                className="gap-1.5 text-xs font-semibold text-destructive rounded-xl"
              >
                <XCircle className="h-3.5 w-3.5" />
                Huỷ {selectedIds.length} đơn
              </AdminButton>
            )}

            <AdminButton
              size="sm"
              variant="ghost"
              onClick={() => setSelectedIds([])}
              className="text-xs rounded-xl"
            >
              Bỏ chọn
            </AdminButton>
          </div>
        </div>
      )}

      {/* 4. Nội dung danh sách đơn hàng */}
      {orders.isLoading ? (
        <TableSkeleton />
      ) : orders.isError ? (
        <ErrorState error={orders.error} onRetry={() => orders.refetch()} />
      ) : displayedItems.length === 0 ? (
        <EmptyState
          title="Không tìm thấy đơn hàng nào"
          description={
            search || paymentFilter || status
              ? 'Thử thay đổi từ khoá tìm kiếm hoặc chuyển sang bộ lọc trạng thái khác.'
              : 'Hiện chưa có đơn hàng nào trong hệ thống.'
          }
        />
      ) : (
        <div className="space-y-4">
          {/* Desktop Table View */}
          <div className="hidden md:block rounded-2xl border bg-card overflow-hidden shadow-2xs">
            <Table>
              <TableHeader className="bg-muted/40">
                <TableRow>
                  <TableHead className="w-10">
                    <input
                      type="checkbox"
                      checked={allSelected}
                      onChange={toggleSelectAll}
                      aria-label="Chọn tất cả đơn hàng trên trang"
                      className="h-4 w-4 rounded border-input text-primary cursor-pointer"
                    />
                  </TableHead>
                  <TableHead className="font-bold">Mã đơn & Ngày</TableHead>
                  <TableHead className="font-bold">Khách hàng</TableHead>
                  <TableHead className="font-bold">Sản phẩm trong kiện</TableHead>
                  <TableHead scope="col" className="font-semibold">Tổng tiền & PTTT</TableHead>
                  <TableHead scope="col" className="font-semibold">Trạng thái</TableHead>
                  <TableHead scope="col" className="text-left font-semibold w-[224px]">Duyệt quy trình</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {displayedItems.map((order) => {
                  const isUpdating = updateStatus.isPending && updateStatus.variables?.id === order.id
                  const isSelected = selectedIds.includes(order.id)
                  const firstItem = order.items?.[0]
                  const totalBookQuantity = order.items?.reduce((sum, item) => sum + item.quantity, 0) ?? 0

                  return (
                    <TableRow
                      key={order.id}
                      className={cn(
                        'hover:bg-muted/30 transition-colors',
                        isSelected && 'bg-primary/[0.03]',
                      )}
                    >
                      <TableCell>
                        <input
                          type="checkbox"
                          checked={isSelected}
                          onChange={() => toggleSelectOne(order.id)}
                          aria-label={`Chọn đơn #${order.orderNumber}`}
                          className="h-4 w-4 rounded border-input text-primary cursor-pointer"
                        />
                      </TableCell>

                      {/* Mã đơn & Thời gian đặt */}
                      <TableCell className="font-mono">
                        <div className="flex items-center gap-1">
                          <Link
                            to={`/admin/orders/${order.id}`}
                            className="font-bold text-foreground hover:text-primary hover:underline transition-colors"
                          >
                            #{order.orderNumber}
                          </Link>
                          <CopyButton value={order.orderNumber} label="Sao chép mã đơn hàng" />
                        </div>
                        <span className="text-[11px] text-muted-foreground block mt-0.5">
                          {formatDateTime(order.createdAt)}
                        </span>
                      </TableCell>

                      {/* Khách hàng */}
                      <TableCell>
                        <div className="font-semibold text-sm text-foreground">{order.shippingName}</div>
                        <a
                          href={`tel:${order.shippingPhone}`}
                          className="text-[11px] text-muted-foreground hover:text-primary transition-colors block"
                        >
                          {order.shippingPhone}
                        </a>
                      </TableCell>

                      {/* Sản phẩm trong kiện (Có thumbnail trực quan) */}
                      <TableCell>
                        <div className="flex items-center gap-2.5 max-w-[280px]">
                          {firstItem && (
                            <div className="relative h-12 w-9 shrink-0 overflow-hidden rounded-md border border-border/80 bg-muted/60 shadow-2xs">
                              <ImageWithFallback
                                src={firstItem.imageUrl}
                                alt={firstItem.bookTitle}
                                className="h-full w-full object-cover"
                                fallback={<BookOpenIcon className="h-4 w-4 m-auto text-muted-foreground/60" />}
                              />
                            </div>
                          )}
                          <div className="min-w-0 flex-1 space-y-0.5">
                            <p
                              className="text-xs font-medium text-foreground truncate"
                              title={firstItem?.bookTitle ?? 'Sản phẩm'}
                            >
                              {firstItem?.bookTitle ?? 'Kiện hàng'}
                            </p>
                            <p className="text-[11px] text-muted-foreground">
                              {order.items.length > 1
                                ? `+${order.items.length - 1} sách khác (Tổng ${totalBookQuantity} cuốn)`
                                : `Số lượng: x${firstItem?.quantity ?? 1}`}
                            </p>
                          </div>
                        </div>
                      </TableCell>

                      {/* Tổng tiền & Phương thức thanh toán */}
                      <TableCell>
                        <div className="font-bold text-sm text-primary">
                          {formatCurrency(order.totalAmount)}
                        </div>
                        <div className="mt-1">
                          {order.paymentMethod === 'BANK_TRANSFER' ? (
                            <span className="inline-flex items-center gap-1 rounded-md border border-border/70 bg-muted/50 px-2 py-0.5 text-[11px] font-medium text-muted-foreground">
                              <QrCode className="h-3 w-3" /> VietQR Sacombank
                            </span>
                          ) : (
                            <span className="inline-flex items-center gap-1 rounded-md border border-border/70 bg-muted/50 px-2 py-0.5 text-[11px] font-medium text-muted-foreground">
                              <CreditCard className="h-3 w-3" /> Thu COD
                            </span>
                          )}
                        </div>
                      </TableCell>

                      {/* Trạng thái đơn */}
                      <TableCell>
                        <StatusBadge status={order.status} type="order" />
                      </TableCell>

                      {/* Nút duyệt trạng thái tuần tự — căn trái với các slot cố định để thẳng hàng giữa các dòng */}
                      <TableCell className="text-left">
                        <div className="flex items-center gap-1.5">
                          {/* Slot 1: Hành động chính */}
                          <div className="w-[108px] shrink-0">
                            {order.status === 'PENDING' && (
                              <AdminButton
                                size="sm"
                                variant="default"
                                disabled={isUpdating}
                                onClick={() => updateStatus.mutate({ id: order.id, nextStatus: 'CONFIRMED' })}
                                className="h-8 w-full justify-center gap-1.5 rounded-lg px-2.5 text-xs font-medium shadow-2xs"
                                title="Xác nhận đơn hàng"
                              >
                                <CheckCircle2 className="h-3.5 w-3.5 shrink-0" />
                                <span>Xác nhận</span>
                              </AdminButton>
                            )}
                            {order.status === 'CONFIRMED' && (
                              <AdminButton
                                size="sm"
                                variant="secondary"
                                disabled={isUpdating}
                                onClick={() => updateStatus.mutate({ id: order.id, nextStatus: 'SHIPPING' })}
                                className="h-8 w-full justify-center gap-1.5 rounded-lg border border-border px-2.5 text-xs font-medium"
                                title="Bắt đầu giao hàng cho shipper"
                              >
                                <Truck className="h-3.5 w-3.5 shrink-0" />
                                <span>Giao hàng</span>
                              </AdminButton>
                            )}
                            {order.status === 'SHIPPING' && (
                              <AdminButton
                                size="sm"
                                variant="outline"
                                disabled={isUpdating}
                                onClick={() => updateStatus.mutate({ id: order.id, nextStatus: 'DELIVERED' })}
                                className="h-8 w-full justify-center gap-1.5 rounded-lg border-emerald-600/30 bg-emerald-500/10 px-2.5 text-xs font-medium text-emerald-700 hover:bg-emerald-500/15 dark:text-emerald-300"
                                title="Xác nhận shipper đã giao hàng thành công"
                              >
                                <PackageCheck className="h-3.5 w-3.5 shrink-0" />
                                <span>Đã giao</span>
                              </AdminButton>
                            )}
                            {(order.status === 'DELIVERED' || order.status === 'CANCELLED') && (
                              <span className="pl-2 text-xs text-muted-foreground/50">—</span>
                            )}
                          </div>

                          {/* Slot 2: Huỷ đơn */}
                          <div className="flex w-8 shrink-0 justify-center">
                            {(order.status === 'PENDING' || order.status === 'CONFIRMED') && (
                              <AdminButton
                                size="sm"
                                variant="ghost"
                                disabled={isUpdating}
                                onClick={() => setCancelTargetId(order.id)}
                                className="h-8 w-8 rounded-lg p-0 text-muted-foreground hover:bg-destructive/10 hover:text-destructive"
                                title="Huỷ đơn hàng"
                                aria-label={`Huỷ đơn #${order.orderNumber}`}
                              >
                                <XCircle className="h-4 w-4" />
                              </AdminButton>
                            )}
                          </div>

                          {/* Slot 3: Xem nhanh mã VietQR */}
                          <div className="flex w-8 shrink-0 justify-center">
                            {order.paymentMethod === 'BANK_TRANSFER' &&
                              order.status !== 'CANCELLED' &&
                              order.status !== 'DELIVERED' && (
                              <AdminButton
                                size="sm"
                                variant="ghost"
                                onClick={() => setQrModalOrder(order)}
                                className="h-8 w-8 rounded-lg p-0 text-muted-foreground hover:bg-muted hover:text-foreground"
                                title="Xem nhanh mã QR Sacombank"
                                aria-label={`Xem mã QR đơn #${order.orderNumber}`}
                              >
                                <QrCode className="h-4 w-4" />
                              </AdminButton>
                            )}
                          </div>

                          {/* Slot 4: Chi tiết đơn */}
                          <Link
                            to={`/admin/orders/${order.id}`}
                            className={cn(
                              buttonVariants({ variant: 'ghost', size: 'sm' }),
                              'ml-auto h-8 w-8 rounded-lg p-0 text-muted-foreground hover:text-foreground',
                            )}
                            title="Xem chi tiết đơn hàng"
                            aria-label={`Xem chi tiết đơn #${order.orderNumber}`}
                          >
                            <ChevronRight className="h-4 w-4" />
                          </Link>
                        </div>
                      </TableCell>
                    </TableRow>
                  )
                })}
              </TableBody>
            </Table>
          </div>

          {/* Mobile Card View */}
          <div className="divide-y rounded-2xl border bg-card md:hidden overflow-hidden shadow-2xs">
            {displayedItems.map((order) => {
              const isUpdating = updateStatus.isPending && updateStatus.variables?.id === order.id
              const isSelected = selectedIds.includes(order.id)
              const firstItem = order.items?.[0]

              return (
                <div key={order.id} className={cn('p-4 space-y-3', isSelected && 'bg-primary/[0.03]')}>
                  <div className="flex items-center justify-between">
                    <div className="flex items-center gap-2">
                      <input
                        type="checkbox"
                        checked={isSelected}
                        onChange={() => toggleSelectOne(order.id)}
                        aria-label={`Chọn đơn #${order.orderNumber}`}
                        className="h-4 w-4 rounded border-input text-primary cursor-pointer shrink-0"
                      />
                      <Link
                        to={`/admin/orders/${order.id}`}
                        className="font-mono font-bold text-sm text-primary hover:underline"
                      >
                        #{order.orderNumber}
                      </Link>
                      <CopyButton value={order.orderNumber} label="Sao chép mã đơn hàng" />
                    </div>
                    <StatusBadge status={order.status} type="order" />
                  </div>

                  {/* Thumbnail & Thông tin tóm tắt */}
                  <div className="flex items-start gap-3 rounded-xl bg-muted/20 p-2.5">
                    {firstItem && (
                      <div className="relative h-14 w-10 shrink-0 overflow-hidden rounded-md border border-border/80 bg-muted/60">
                        <ImageWithFallback
                          src={firstItem.imageUrl}
                          alt={firstItem.bookTitle}
                          className="h-full w-full object-cover"
                          fallback={<BookOpenIcon className="h-4 w-4 m-auto text-muted-foreground/60" />}
                        />
                      </div>
                    )}
                    <div className="min-w-0 flex-1 space-y-1 text-xs">
                      <p className="font-semibold text-foreground line-clamp-1">{firstItem?.bookTitle ?? 'Sản phẩm'}</p>
                      <div className="flex justify-between text-muted-foreground">
                        <span>{order.items.length > 1 ? `+${order.items.length - 1} cuốn khác` : `x${firstItem?.quantity ?? 1}`}</span>
                        <span className="font-bold text-primary">{formatCurrency(order.totalAmount)}</span>
                      </div>
                    </div>
                  </div>

                  {/* Người nhận & PTTT */}
                  <div className="flex items-center justify-between text-xs text-muted-foreground">
                    <span>
                      {order.shippingName} · <strong className="text-foreground">{order.shippingPhone}</strong>
                    </span>
                    <span>
                      {order.paymentMethod === 'BANK_TRANSFER' ? (
                        <span className="text-blue-600 font-semibold">VietQR</span>
                      ) : (
                        <span className="text-amber-600 font-semibold">COD</span>
                      )}
                    </span>
                  </div>

                  {/* Footer Mobile: Ngày tạo & Nút duyệt */}
                  <div className="flex items-center justify-between pt-2 border-t border-border/50 text-xs">
                    <span className="text-muted-foreground">{formatDateTime(order.createdAt)}</span>

                    <div className="flex items-center gap-1.5">
                      {order.status === 'PENDING' && (
                        <>
                          <AdminButton
                            size="sm"
                            disabled={isUpdating}
                            onClick={() => updateStatus.mutate({ id: order.id, nextStatus: 'CONFIRMED' })}
                            className="h-7 px-2.5 text-xs font-semibold rounded-lg bg-blue-600 hover:bg-blue-700"
                          >
                            Xác nhận
                          </AdminButton>
                          <AdminButton
                            size="sm"
                            variant="outline"
                            disabled={isUpdating}
                            onClick={() => setCancelTargetId(order.id)}
                            className="h-7 px-2 text-xs text-destructive border-destructive/30"
                          >
                            <XCircle className="h-3.5 w-3.5" />
                          </AdminButton>
                        </>
                      )}

                      {order.status === 'CONFIRMED' && (
                        <>
                          <AdminButton
                            size="sm"
                            disabled={isUpdating}
                            onClick={() => updateStatus.mutate({ id: order.id, nextStatus: 'SHIPPING' })}
                            className="h-7 px-2.5 text-xs font-semibold rounded-lg bg-purple-600 hover:bg-purple-700"
                          >
                            Giao hàng
                          </AdminButton>
                          <AdminButton
                            size="sm"
                            variant="outline"
                            disabled={isUpdating}
                            onClick={() => setCancelTargetId(order.id)}
                            className="h-7 px-2 text-xs text-destructive border-destructive/30"
                          >
                            <XCircle className="h-3.5 w-3.5" />
                          </AdminButton>
                        </>
                      )}

                      {order.status === 'SHIPPING' && (
                        <AdminButton
                          size="sm"
                          disabled={isUpdating}
                          onClick={() => updateStatus.mutate({ id: order.id, nextStatus: 'DELIVERED' })}
                          className="h-7 px-2.5 text-xs font-semibold rounded-lg bg-emerald-600 hover:bg-emerald-700"
                        >
                          Đã giao
                        </AdminButton>
                      )}

                      {order.paymentMethod === 'BANK_TRANSFER' &&
                        order.status !== 'CANCELLED' &&
                        order.status !== 'DELIVERED' && (
                        <AdminButton
                          size="sm"
                          variant="ghost"
                          onClick={() => setQrModalOrder(order)}
                          className="h-7 w-7 p-0 text-blue-600"
                        >
                          <QrCode className="h-3.5 w-3.5" />
                        </AdminButton>
                      )}

                      <Link
                        to={`/admin/orders/${order.id}`}
                        className={cn(buttonVariants({ variant: 'ghost', size: 'sm' }), 'h-7 px-2 text-xs')}
                      >
                        <ChevronRight className="h-3.5 w-3.5" />
                      </Link>
                    </div>
                  </div>
                </div>
              )
            })}
          </div>

          {orders.data && (
            <Pagination
              page={orders.data.page}
              totalPages={orders.data.totalPages}
              totalElements={orders.data.totalElements}
              onPageChange={handlePageChange}
            />
          )}
        </div>
      )}

      {/* Modal hiển thị nhanh mã QR Sacombank */}
      <Dialog
        open={Boolean(qrModalOrder)}
        onClose={() => setQrModalOrder(null)}
        title={`Mã VietQR Sacombank — Đơn #${qrModalOrder?.orderNumber ?? ''}`}
      >
        {qrModalOrder && (
          <div className="space-y-4 pt-2">
            <SacombankPaymentCard
              amount={qrModalOrder.totalAmount}
              orderNumber={qrModalOrder.orderNumber}
              layout="vertical"
              hideHeader={true}
              className="text-xs shadow-none border-0 p-0"
            />
          </div>
        )}
      </Dialog>

      {/* Dialog xác nhận huỷ đơn */}
      <ConfirmDialog
        open={cancelTargetId != null}
        title="Huỷ đơn hàng này?"
        description="Đơn hàng sẽ chuyển sang trạng thái đã huỷ. Thao tác này không thể hoàn tác."
        confirmLabel="Xác nhận huỷ"
        destructive
        loading={updateStatus.isPending}
        onConfirm={() => cancelTargetId && handleCancelOrder(cancelTargetId)}
        onClose={() => setCancelTargetId(null)}
      />

      {/* Huỷ cả lô là thao tác phá huỷ hàng loạt nên bắt buộc phải xác nhận. */}
      <ConfirmDialog
        open={bulkCancelOpen}
        title={`Huỷ ${selectedIds.length} đơn hàng?`}
        description="Chỉ những đơn đang chờ hoặc đã xác nhận mới chuyển được sang trạng thái đã huỷ. Voucher của các đơn bị huỷ sẽ được trả lại ví. Thao tác này không thể hoàn tác."
        confirmLabel={`Huỷ ${selectedIds.length} đơn`}
        destructive
        onConfirm={() => handleBulkAdvance('CANCELLED')}
        onClose={() => setBulkCancelOpen(false)}
      />
    </div>
  )
}

function BookOpenIcon({ className }: { className?: string }) {
  return <Package className={className} />
}
