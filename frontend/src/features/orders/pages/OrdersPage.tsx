import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import {
  BookOpen,
  Calendar,
  CheckCircle2,
  ChevronRight,
  Clock,
  Package,
  QrCode,
  RotateCcw,
  Search,
  ShoppingBag,
  Truck,
  X,
  XCircle,
} from 'lucide-react'
import { ordersApi } from '@/api/orders.ts'
import { cartApi } from '@/api/cart.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { formatCurrency, formatDateTime } from '@/lib/format.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { buttonVariants } from '@/features/shared/ui/button-variants.ts'
import { Button } from '@/features/shared/ui/Button.tsx'
import { CopyButton } from '@/features/shared/ui/CopyButton.tsx'
import { Dialog } from '@/features/shared/ui/Dialog.tsx'
import { EmptyState } from '@/features/shared/ui/EmptyState.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { PageHeader } from '@/features/shared/ui/PageHeader.tsx'
import { Pagination } from '@/features/shared/ui/Pagination.tsx'
import { Skeleton } from '@/features/shared/ui/Skeleton.tsx'
import { StatusBadge } from '@/features/shared/ui/StatusBadge.tsx'
import { SacombankPaymentCard } from '@/features/orders/components/SacombankPaymentCard.tsx'
import { cn } from '@/lib/utils.ts'
import type { OrderSummaryResponse } from '@/types/commerce.ts'

const PAGE_SIZE = 10

const STATUS_TABS = [
  { key: 'ALL', label: 'Tất cả' },
  { key: 'PENDING', label: 'Chờ xác nhận', icon: Clock },
  { key: 'CONFIRMED', label: 'Đã xác nhận', icon: CheckCircle2 },
  { key: 'SHIPPING', label: 'Đang giao', icon: Truck },
  { key: 'DELIVERED', label: 'Đã nhận', icon: CheckCircle2 },
  { key: 'CANCELLED', label: 'Đã huỷ', icon: XCircle },
]

/** Thumbnail ảnh bìa sách trong đơn hàng kèm fallback gradient sapphire sang trọng. */
function OrderBookThumb({
  imageUrl,
  title,
  className,
}: {
  imageUrl?: string | null
  title?: string
  className?: string
}) {
  const [hasError, setHasError] = useState(false)

  if (!imageUrl || hasError) {
    return (
      <div
        className={cn(
          'w-14 h-20 sm:w-16 sm:h-22 shrink-0 rounded-xl border border-slate-200/80 dark:border-slate-800 shadow-xs bg-gradient-to-br from-sky-600 via-indigo-600 to-slate-900 flex flex-col items-center justify-center p-1.5 text-white overflow-hidden',
          className,
        )}
        title={title}
      >
        <BookOpen className="h-5 w-5 text-sky-200 mb-1 shrink-0" />
        <span className="text-[9px] line-clamp-2 text-center text-sky-100 font-medium leading-tight">
          {title || 'Sách'}
        </span>
      </div>
    )
  }

  return (
    <img
      src={imageUrl}
      alt={title ?? 'Bìa sách'}
      referrerPolicy="no-referrer"
      onError={() => setHasError(true)}
      className={cn(
        'w-14 h-20 sm:w-16 sm:h-22 shrink-0 object-cover rounded-xl border border-slate-200/80 dark:border-slate-800 shadow-xs bg-muted',
        className,
      )}
    />
  )
}

/** Khối hiển thị ảnh bìa sách trực quan (1 cuốn hoặc chuỗi thumbnail + overlay +N). */
function OrderBookPreview({ order }: { order: OrderSummaryResponse }) {
  const items = order.items ?? []

  // 1. Trường hợp đơn không có mảng items trả về từ backend (fallback dữ liệu cũ)
  if (items.length === 0) {
    return (
      <div className="flex items-center gap-3.5">
        <OrderBookThumb title={`Đơn hàng ${order.orderNumber}`} />
        <div className="min-w-0 flex-1">
          <p className="font-semibold text-sm sm:text-base text-foreground">
            Đơn hàng gồm {order.itemCount} cuốn sách
          </p>
          <p className="text-xs text-muted-foreground mt-0.5">
            Nhấn &quot;Chi tiết đơn&quot; để xem danh sách sản phẩm và hành trình giao hàng.
          </p>
        </div>
      </div>
    )
  }

  // 2. Trường hợp đơn có đúng 1 cuốn sách: Hiển thị bìa rõ nét + Tên sách + Tag x1 + Giá
  if (items.length === 1) {
    const single = items[0]
    return (
      <div className="flex items-center gap-3.5">
        <OrderBookThumb imageUrl={single.imageUrl} title={single.title} />
        <div className="min-w-0 flex-1 space-y-1">
          <p className="font-semibold text-sm sm:text-base text-foreground line-clamp-2 leading-snug">
            {single.title}
          </p>
          <div className="flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
            <span className="inline-flex items-center rounded-md bg-muted px-2 py-0.5 text-xs font-semibold text-foreground">
              x{single.quantity}
            </span>
            <span>•</span>
            <span className="font-medium text-slate-700 dark:text-slate-300">
              {formatCurrency(single.unitPrice)}
            </span>
          </div>
        </div>
      </div>
    )
  }

  // 3. Trường hợp đơn có nhiều cuốn sách (>= 2 cuốn): Thumbnail Gallery dạng hàng ngang
  const firstBook = items[0]
  const otherCount = items.slice(1).reduce((acc, it) => acc + it.quantity, 0)
  const maxVisibleThumbs = 3
  const visibleItems = items.slice(0, maxVisibleThumbs)
  const hasMoreThumbs = items.length > maxVisibleThumbs
  const remainingCount = items.length - maxVisibleThumbs

  return (
    <div className="space-y-3">
      {/* Thumbnail Gallery Row */}
      <div className="flex items-center gap-2 sm:gap-2.5 overflow-x-auto pb-1 scrollbar-none">
        {visibleItems.map((item, idx) => (
          <OrderBookThumb
            key={item.bookId ?? idx}
            imageUrl={item.imageUrl}
            title={item.title}
          />
        ))}

        {/* Thumbnail thứ 4 với overlay +N cuốn nếu quá 3 đầu sách */}
        {hasMoreThumbs && (
          <div className="relative w-14 h-20 sm:w-16 sm:h-22 shrink-0 rounded-xl overflow-hidden border border-slate-200/80 dark:border-slate-800 shadow-xs">
            <OrderBookThumb
              imageUrl={items[maxVisibleThumbs]?.imageUrl}
              title={items[maxVisibleThumbs]?.title}
              className="w-full h-full"
            />
            <div className="absolute inset-0 bg-slate-900/80 backdrop-blur-[2px] flex items-center justify-center text-white font-bold text-sm sm:text-base">
              +{remainingCount}
            </div>
          </div>
        )}
      </div>

      {/* Dòng mô tả text: [Tên cuốn đầu tiên] và [N] cuốn khác */}
      <p className="text-xs sm:text-sm text-muted-foreground line-clamp-1">
        <span className="font-semibold text-foreground">{firstBook.title}</span>
        {otherCount > 0 && <span> và {otherCount} cuốn khác</span>}
      </p>
    </div>
  )
}

/**
 * Lịch sử đơn hàng của khách hàng (Chuẩn E-commerce 2026):
 * - Bộ lọc Tab trạng thái đơn hàng (Tất cả, Chờ xác nhận, Đang giao, Đã nhận, Đã huỷ)
 * - Thanh tìm kiếm trực tiếp theo mã đơn hàng hoặc tên sách
 * - Thao tác nhanh trên card: [Chi tiết đơn], [Mua lại đơn], [Mở QR thanh toán]
 * - Popup VietQR Sacombank xem ngay tại trang danh sách không cần chuyển trang
 */
export function OrdersPage() {
  const [page, setPage] = useState(1)
  const [selectedStatus, setSelectedStatus] = useState<string>('ALL')
  const [searchQuery, setSearchQuery] = useState('')
  const [activeQrOrder, setActiveQrOrder] = useState<OrderSummaryResponse | null>(null)
  const [reorderingId, setReorderingId] = useState<string | null>(null)

  const queryClient = useQueryClient()
  const toast = useToast()

  const params = { page, size: PAGE_SIZE }

  const orders = useQuery({
    queryKey: queryKeys.myOrders(params),
    queryFn: () => ordersApi.myOrders(params),
  })

  const allItems = orders.data?.items ?? []

  // Đếm số lượng theo trạng thái
  const countsByStatus = allItems.reduce<Record<string, number>>((acc, item) => {
    acc[item.status] = (acc[item.status] ?? 0) + 1
    return acc
  }, {})

  // Lọc theo trạng thái và từ khoá tìm kiếm
  const filteredItems = allItems.filter((order) => {
    const matchStatus = selectedStatus === 'ALL' || order.status === selectedStatus
    const query = searchQuery.trim().toLowerCase()
    const matchQuery =
      !query ||
      order.orderNumber.toLowerCase().includes(query) ||
      (order.items ?? []).some((it) => it.title?.toLowerCase().includes(query))

    return matchStatus && matchQuery
  })

  // Mua lại đơn hàng
  const handleReorder = async (order: OrderSummaryResponse) => {
    setReorderingId(order.id)
    try {
      for (const item of order.items ?? []) {
        if (item.bookId) {
          await cartApi.add({ bookId: item.bookId, quantity: item.quantity })
        }
      }
      toast.success('Đã thêm toàn bộ sản phẩm vào giỏ hàng!')
      void queryClient.invalidateQueries({ queryKey: queryKeys.cart })
      window.dispatchEvent(new CustomEvent('open-cart-drawer'))
    } catch {
      toast.error('Có lỗi khi thêm lại sản phẩm vào giỏ hàng')
    } finally {
      setReorderingId(null)
    }
  }

  return (
    <div className="space-y-6 max-w-5xl mx-auto pb-12">
      <PageHeader
        title="Đơn Hàng Của Tôi"
        description="Theo dõi hành trình vận chuyển, kiểm tra tình trạng thanh toán và lịch sử mua sắm của bạn."
      />

      {/* 1. Thanh tìm kiếm và Tabs lọc trạng thái */}
      <div className="space-y-3">
        {/* Search Bar */}
        <div className="relative">
          <Search className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
          <Input
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder="Tìm theo mã đơn hàng (#ORD-...) hoặc tên cuốn sách…"
            className="pl-10 pr-9 rounded-xl h-10 text-xs sm:text-sm bg-card"
          />
          {searchQuery && (
            <button
              type="button"
              onClick={() => setSearchQuery('')}
              className="absolute right-3 top-1/2 -translate-y-1/2 text-muted-foreground hover:text-foreground p-0.5"
            >
              <X className="h-4 w-4" />
            </button>
          )}
        </div>

        {/* Status Filter Tabs */}
        <div className="flex items-center gap-1.5 overflow-x-auto pb-1 scrollbar-none border-b border-border/60">
          {STATUS_TABS.map((tab) => {
            const isSelected = selectedStatus === tab.key
            const count = tab.key === 'ALL' ? allItems.length : (countsByStatus[tab.key] ?? 0)

            return (
              <button
                key={tab.key}
                type="button"
                onClick={() => setSelectedStatus(tab.key)}
                className={cn(
                  'flex items-center gap-1.5 px-3.5 py-2 text-xs font-semibold rounded-t-xl transition-all cursor-pointer whitespace-nowrap border-b-2',
                  isSelected
                    ? 'border-primary text-primary bg-primary/5'
                    : 'border-transparent text-muted-foreground hover:text-foreground hover:bg-muted/40',
                )}
              >
                <span>{tab.label}</span>
                {count > 0 && (
                  <span
                    className={cn(
                      'px-1.5 py-0.2 rounded-full text-[10px] font-bold',
                      isSelected ? 'bg-primary text-white' : 'bg-muted text-muted-foreground',
                    )}
                  >
                    {count}
                  </span>
                )}
              </button>
            )
          })}
        </div>
      </div>

      {/* 2. Danh sách đơn hàng */}
      {orders.isLoading ? (
        <div className="space-y-4">
          {Array.from({ length: 3 }).map((_, index) => (
            <div key={index} className="rounded-2xl border border-border/80 bg-card p-5 space-y-4">
              <div className="flex items-center justify-between">
                <Skeleton className="h-5 w-32" />
                <Skeleton className="h-6 w-24 rounded-full" />
              </div>
              <div className="flex items-center gap-3">
                <Skeleton className="h-20 w-16 rounded-xl" />
                <div className="space-y-2 flex-1">
                  <Skeleton className="h-4 w-3/4" />
                  <Skeleton className="h-3 w-1/4" />
                </div>
              </div>
              <div className="border-t pt-3 flex items-center justify-between">
                <Skeleton className="h-5 w-28" />
                <Skeleton className="h-8 w-24 rounded-xl" />
              </div>
            </div>
          ))}
        </div>
      ) : orders.isError ? (
        <ErrorState error={orders.error} onRetry={() => orders.refetch()} />
      ) : allItems.length === 0 ? (
        <EmptyState
          icon={ShoppingBag}
          title="Bạn chưa có đơn hàng nào"
          description="Hãy khám phá các đầu sách thú vị và trải nghiệm dịch vụ mua sắm tại Novera."
          action={
            <Link to="/books" className={cn(buttonVariants(), 'rounded-xl')}>
              Khám phá sách ngay
            </Link>
          }
        />
      ) : filteredItems.length === 0 ? (
        <div className="rounded-2xl border border-border/80 bg-card p-10 text-center space-y-3">
          <Package className="h-10 w-10 text-muted-foreground/60 mx-auto" />
          <h3 className="font-bold text-base text-foreground">Không tìm thấy đơn hàng phù hợp</h3>
          <p className="text-xs text-muted-foreground max-w-md mx-auto">
            {searchQuery
              ? `Không có đơn hàng nào khớp với từ khoá "${searchQuery}".`
              : 'Không có đơn hàng nào trong trạng thái đã chọn.'}
          </p>
          <Button
            variant="outline"
            size="sm"
            onClick={() => {
              setSelectedStatus('ALL')
              setSearchQuery('')
            }}
            className="rounded-xl text-xs cursor-pointer"
          >
            Xem tất cả đơn hàng
          </Button>
        </div>
      ) : (
        <div className="space-y-4">
          {filteredItems.map((order) => (
            <div
              key={order.id}
              className="group rounded-2xl border border-border/80 bg-card p-4 sm:p-5 shadow-xs transition-all hover:border-primary/40 hover:shadow-md space-y-4"
            >
              {/* Header: Mã đơn + Ngày đặt + Status badge */}
              <div className="flex flex-wrap items-center justify-between gap-2.5 border-b border-border/60 pb-3">
                <div className="flex flex-wrap items-center gap-2 sm:gap-3">
                  <Link
                    to={`/orders/${order.id}`}
                    className="font-mono font-bold text-sm sm:text-base text-foreground hover:text-primary transition-colors flex items-center gap-1.5"
                  >
                    <Package className="h-4 w-4 text-primary" />
                    <span>#{order.orderNumber}</span>
                  </Link>
                  <CopyButton value={order.orderNumber} label="Sao chép mã đơn hàng" />
                  <span className="text-xs text-muted-foreground flex items-center gap-1">
                    <Calendar className="h-3.5 w-3.5 opacity-60" />
                    {formatDateTime(order.createdAt)}
                  </span>
                </div>
                <div>
                  <StatusBadge status={order.status} />
                </div>
              </div>

              {/* Body: Danh sách ảnh bìa sách */}
              <div className="py-1">
                <OrderBookPreview order={order} />
              </div>

              {/* Footer: Tổng tiền + Các nút thao tác nhanh */}
              <div className="flex flex-wrap items-center justify-between gap-3 border-t border-border/60 pt-3">
                <div className="flex items-baseline gap-2">
                  <span className="text-xs text-muted-foreground font-medium">Tổng thanh toán:</span>
                  <span className="text-base sm:text-lg font-extrabold text-primary tracking-tight">
                    {formatCurrency(order.totalAmount)}
                  </span>
                </div>

                <div className="flex items-center gap-2">
                  {/* Quét mã QR nếu đơn PENDING */}
                  {order.status === 'PENDING' && (
                    <Button
                      variant="outline"
                      size="sm"
                      onClick={() => setActiveQrOrder(order)}
                      className="rounded-xl text-xs font-semibold gap-1 text-blue-600 dark:text-blue-400 border-blue-200 dark:border-blue-900/60 hover:bg-blue-50 dark:hover:bg-blue-950/40 cursor-pointer shadow-2xs"
                    >
                      <QrCode className="h-3.5 w-3.5" />
                      <span>Quét QR thanh toán</span>
                    </Button>
                  )}

                  {/* Mua lại nếu đơn đã giao thành công */}
                  {order.status === 'DELIVERED' && (
                    <Button
                      variant="outline"
                      size="sm"
                      onClick={() => handleReorder(order)}
                      disabled={reorderingId === order.id}
                      className="rounded-xl text-xs font-semibold gap-1 cursor-pointer shadow-2xs"
                    >
                      <RotateCcw className="h-3.5 w-3.5" />
                      <span>{reorderingId === order.id ? 'Đang thêm…' : 'Mua lại'}</span>
                    </Button>
                  )}

                  {/* Chi tiết đơn */}
                  <Link
                    to={`/orders/${order.id}`}
                    className={cn(
                      buttonVariants({ variant: 'default', size: 'sm' }),
                      'rounded-xl text-xs font-semibold gap-1 bg-primary text-primary-foreground hover:bg-primary/90 transition-all shadow-2xs cursor-pointer',
                    )}
                  >
                    <span>Chi tiết đơn</span>
                    <ChevronRight className="h-3.5 w-3.5" />
                  </Link>
                </div>
              </div>
            </div>
          ))}

          {/* Pagination */}
          {orders.data && orders.data.totalPages > 1 && (
            <div className="border-t pt-4">
              <Pagination
                page={orders.data.page}
                totalPages={orders.data.totalPages}
                totalElements={orders.data.totalElements}
                onPageChange={setPage}
              />
            </div>
          )}
        </div>
      )}

      {/* 3. Popup VietQR Thanh toán Sacombank trực tiếp từ danh sách đơn */}
      {activeQrOrder && (
        <Dialog
          open={Boolean(activeQrOrder)}
          onClose={() => setActiveQrOrder(null)}
          title="Mã VietQR Thanh Toán Đơn Hàng"
          description={`Quét mã QR từ ứng dụng ngân hàng để hoàn tất thanh toán đơn hàng #${activeQrOrder.orderNumber}`}
          className="max-w-xl rounded-3xl p-5 sm:p-6"
        >
          <div className="space-y-4 pt-1">
            <SacombankPaymentCard
              amount={activeQrOrder.totalAmount}
              orderNumber={activeQrOrder.orderNumber}
              layout="vertical"
              hideHeader={true}
              className="shadow-none border-0 p-0 bg-transparent"
            />
            <div className="border-t border-border/60 pt-3 flex justify-end">
              <Button
                variant="outline"
                size="sm"
                onClick={() => setActiveQrOrder(null)}
                className="rounded-xl px-4 text-xs font-semibold cursor-pointer"
              >
                Đã hiểu & Đóng
              </Button>
            </div>
          </div>
        </Dialog>
      )}
    </div>
  )
}
