import { useState } from 'react'
import { flushSync } from 'react-dom'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  ArrowLeft,
  Calendar,
  Check,
  CheckCircle2,
  Clock,
  Copy,
  CreditCard,
  FileText,
  MapPin,
  Package,
  PackageCheck,
  Phone,
  Printer,
  QrCode,
  Receipt,
  Truck,
  User,
  XCircle,
} from 'lucide-react'
import { ordersApi } from '@/api/orders.ts'
import { errorMessage } from '@/api/client.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { formatCurrency, formatDateTime } from '@/lib/format.ts'
import type { OrderStatus } from '@/types/commerce.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { AdminButton } from '@/features/admin/ui/AdminButton.tsx'
import { Breadcrumbs } from '@/features/admin/ui/Breadcrumbs.tsx'
import { OrderInternalNotesPanel } from '@/features/admin/components/OrderInternalNotesPanel.tsx'
import { ConfirmDialog } from '@/features/shared/ui/ConfirmDialog.tsx'
import { CopyButton } from '@/features/shared/ui/CopyButton.tsx'
import { Dialog } from '@/features/shared/ui/Dialog.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { ImageWithFallback } from '@/features/shared/ui/ImageWithFallback.tsx'
import { PageSpinner } from '@/features/shared/ui/Spinner.tsx'
import { StatusBadge } from '@/features/shared/ui/StatusBadge.tsx'
import { SacombankPaymentCard } from '@/features/orders/components/SacombankPaymentCard.tsx'
import {
  OrderPrintDocuments,
  type PrintDocumentMode,
} from '@/features/orders/components/OrderPrintDocuments.tsx'
import { cn } from '@/lib/utils.ts'

const ORDER_STEPS = [
  { key: 'PENDING', label: '1. Chờ xác nhận', icon: Clock },
  { key: 'CONFIRMED', label: '2. Đã xác nhận', icon: FileText },
  { key: 'SHIPPING', label: '3. Đang giao hàng', icon: Truck },
  { key: 'DELIVERED', label: '4. Đã giao thành công', icon: PackageCheck },
]

function getStepIndex(status: OrderStatus): number {
  switch (status) {
    case 'PENDING':
      return 0
    case 'CONFIRMED':
      return 1
    case 'SHIPPING':
      return 2
    case 'DELIVERED':
      return 3
    case 'CANCELLED':
      return -1
    default:
      return 0
  }
}

/**
 * Chi tiết đơn hàng (Admin) — Chuẩn SaaS Vận hành 2026:
 * - Bố cục tỉ lệ vàng 7:5 phân chia khoa học giữa Kiện hàng và Thông tin giao nhận.
 * - Danh sách sản phẩm kèm thumbnail bìa 3:4 sắc nét giúp nhân viên kho đối soát cực nhanh.
 * - Chuyển khối VietQR Sacombank vào Popup Dialog, giúp trang luôn gọn gàng và không chiếm chỗ.
 * - In 2 loại mẫu riêng biệt: phiếu đóng gói/giao hàng và hoá đơn bán hàng.
 * - Ghi chú nội bộ để các ca bàn giao thông tin qua đơn, khách không nhìn thấy.
 * - Tiện ích sao chép địa chỉ 1-click để dán nhanh vào phần mềm đơn vị vận chuyển.
 */
export function AdminOrderDetailPage() {
  const { id = '' } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const toast = useToast()

  const [cancelOpen, setCancelOpen] = useState(false)
  const [qrOpen, setQrOpen] = useState(false)
  const [printMode, setPrintMode] = useState<PrintDocumentMode>('packing-slip')
  const [copiedAddress, setCopiedAddress] = useState(false)
  const [copiedPhone, setCopiedPhone] = useState(false)

  const order = useQuery({
    queryKey: queryKeys.adminOrder(id),
    queryFn: () => ordersApi.adminDetail(id),
    enabled: Boolean(id),
  })

  const updateStatus = useMutation({
    mutationFn: (status: OrderStatus) => ordersApi.updateStatus(id, status),
    onSuccess: (updated) => {
      toast.success('Đã cập nhật trạng thái đơn hàng', `Mã đơn #${updated.orderNumber}`)
      void queryClient.invalidateQueries({ queryKey: queryKeys.adminOrder(id) })
      void queryClient.invalidateQueries({ queryKey: ['orders', 'admin'] })
      void queryClient.invalidateQueries({ queryKey: ['admin', 'dashboard'] })
    },
    onError: (error) => toast.error('Không thể cập nhật trạng thái', errorMessage(error)),
  })

  if (order.isLoading) return <PageSpinner label="Đang tải chi tiết đơn hàng…" />
  if (order.isError || !order.data) return <ErrorState error={order.error} onRetry={() => order.refetch()} />

  const data = order.data
  const isCancelled = data.status === 'CANCELLED'
  const isDelivered = data.status === 'DELIVERED'
  const currentStep = getStepIndex(data.status)

  // Tính toán số lượng sách
  const totalQuantity = data.items.reduce((sum, item) => sum + item.quantity, 0)
  // `discountAmount` đã bao gồm phần trừ phí ship, tách riêng để không tính trùng.
  const shippingFee = data.shippingFee ?? 0
  const shippingDiscount = data.shippingDiscount ?? 0
  const discount = Math.max((data.discountAmount ?? 0) - shippingDiscount, 0)

  // Sao chép địa chỉ giao hàng
  const handleCopyAddress = () => {
    const fullText = `${data.shippingName} - ${data.shippingPhone}\n${data.shippingAddress}`
    void navigator.clipboard.writeText(fullText)
    setCopiedAddress(true)
    toast.success('Đã sao chép thông tin người nhận và địa chỉ')
    setTimeout(() => setCopiedAddress(false), 2000)
  }

  // Sao chép SĐT
  const handleCopyPhone = () => {
    void navigator.clipboard.writeText(data.shippingPhone)
    setCopiedPhone(true)
    toast.success('Đã sao chép số điện thoại')
    setTimeout(() => setCopiedPhone(false), 2000)
  }

  // flushSync để DOM đổi mẫu in xong rồi mới mở hộp thoại in — nếu chỉ setState,
  // window.print() có thể kịp in ra mẫu cũ.
  const printDocument = (mode: PrintDocumentMode) => {
    flushSync(() => setPrintMode(mode))
    window.print()
  }

  return (
    <>
      {/* Mẫu in chỉ hiển thị khi in: phiếu giao hàng hoặc hoá đơn bán hàng. */}
      <OrderPrintDocuments order={data} mode={printMode} />

      {/* ========================================================================= */}
      {/* GIAO DIỆN MÀN HÌNH TƯƠNG TÁC ADMIN (SCREEN ONLY) */}
      {/* ========================================================================= */}
      <div className="space-y-6 max-w-6xl mx-auto pb-12 print:hidden">
        <Breadcrumbs
          items={[
            { label: 'Quản lý đơn hàng', to: '/admin/orders' },
            { label: `Đơn #${data.orderNumber}` },
          ]}
        />

        {/* Navigation Bar & Header Actions */}
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <AdminButton
            variant="ghost"
            size="sm"
            onClick={() => navigate('/admin/orders')}
            className="-ml-2 w-fit gap-1.5 text-muted-foreground hover:text-foreground rounded-xl"
          >
            <ArrowLeft className="h-4 w-4" /> Danh sách đơn hàng
          </AdminButton>

          <div className="flex flex-wrap items-center gap-2">
            <AdminButton
              variant="outline"
              size="sm"
              onClick={() => printDocument('packing-slip')}
              className="gap-1.5 rounded-xl border-border/80 shadow-2xs hover:bg-muted"
              title="In phiếu đóng gói kèm theo kiện hàng"
            >
              <Printer className="h-4 w-4" />
              <span>In phiếu giao hàng</span>
            </AdminButton>
            <AdminButton
              variant="outline"
              size="sm"
              onClick={() => printDocument('invoice')}
              className="gap-1.5 rounded-xl border-border/80 shadow-2xs hover:bg-muted"
              title="In hoá đơn bán hàng để đối soát"
            >
              <Receipt className="h-4 w-4" />
              <span>In hoá đơn</span>
            </AdminButton>
          </div>
        </div>

        {/* Header Card với Status Badge & Các nút hành động chính */}
        <div className="flex flex-col md:flex-row md:items-center justify-between gap-4 rounded-2xl border bg-card p-5 sm:p-6 shadow-2xs">
          <div className="space-y-1">
            <div className="flex flex-wrap items-center gap-3">
              <h1 className="text-2xl font-bold tracking-tight text-foreground">
                Đơn #{data.orderNumber}
              </h1>
              <CopyButton value={data.orderNumber} label="Sao chép mã đơn hàng" />
              <StatusBadge status={data.status} type="order" />
            </div>
            <p className="text-xs sm:text-sm text-muted-foreground flex items-center gap-1.5">
              <Calendar className="h-3.5 w-3.5" /> Đặt lúc {formatDateTime(data.createdAt)}
            </p>
          </div>

          {/* Nút hành động phê duyệt tuần tự */}
          <div className="flex flex-wrap items-center gap-2">
            {data.status === 'PENDING' && (
              <>
                <AdminButton
                  variant="default"
                  loading={updateStatus.isPending}
                  onClick={() => updateStatus.mutate('CONFIRMED')}
                  className="gap-1.5 font-semibold bg-blue-600 hover:bg-blue-700 rounded-xl px-4"
                >
                  <CheckCircle2 className="h-4 w-4" /> Xác nhận đơn hàng
                </AdminButton>
                <AdminButton
                  variant="outline"
                  onClick={() => setCancelOpen(true)}
                  className="text-destructive border-destructive/30 hover:bg-destructive/10 rounded-xl"
                >
                  <XCircle className="h-4 w-4 mr-1" /> Huỷ đơn
                </AdminButton>
              </>
            )}

            {data.status === 'CONFIRMED' && (
              <>
                <AdminButton
                  variant="default"
                  loading={updateStatus.isPending}
                  onClick={() => updateStatus.mutate('SHIPPING')}
                  className="gap-1.5 font-semibold bg-purple-600 hover:bg-purple-700 rounded-xl px-4"
                >
                  <Truck className="h-4 w-4" /> Bắt đầu giao hàng
                </AdminButton>
                <AdminButton
                  variant="outline"
                  onClick={() => setCancelOpen(true)}
                  className="text-destructive border-destructive/30 hover:bg-destructive/10 rounded-xl"
                >
                  <XCircle className="h-4 w-4 mr-1" /> Huỷ đơn
                </AdminButton>
              </>
            )}

            {data.status === 'SHIPPING' && (
              <AdminButton
                variant="default"
                loading={updateStatus.isPending}
                onClick={() => updateStatus.mutate('DELIVERED')}
                className="gap-1.5 font-semibold bg-emerald-600 hover:bg-emerald-700 rounded-xl px-4"
              >
                <PackageCheck className="h-4 w-4" /> Xác nhận đã giao thành công
              </AdminButton>
            )}
          </div>
        </div>

        {/* Stepper tiến trình tuần tự */}
        <div className="rounded-2xl border bg-card p-4 sm:p-6 shadow-2xs">
          <h2 className="text-xs font-bold text-muted-foreground uppercase tracking-wider mb-4 flex items-center gap-2">
            <Truck className="h-4 w-4 text-primary" /> Tiến trình xử lý đơn hàng
          </h2>

          {isCancelled ? (
            <div className="flex items-center gap-3 rounded-xl bg-destructive/10 p-4 text-destructive border border-destructive/20">
              <XCircle className="h-6 w-6 shrink-0" />
              <div>
                <p className="font-semibold text-sm">Đơn hàng đã bị huỷ</p>
                <p className="text-xs text-muted-foreground mt-0.5">
                  Đơn hàng này không còn được xử lý tiếp. Tồn kho sản phẩm đã được hoàn lại về hệ thống.
                </p>
              </div>
            </div>
          ) : (
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 sm:gap-2">
              {ORDER_STEPS.map((step, idx) => {
                const Icon = step.icon
                const isDone = idx <= currentStep
                const isCurrent = idx === currentStep

                return (
                  <div key={step.key} className="flex flex-col items-center text-center relative group">
                    {/* Connecting line (Desktop) */}
                    {idx < ORDER_STEPS.length - 1 && (
                      <div
                        className={cn(
                          'hidden sm:block absolute top-4.5 left-1/2 w-full h-1 -z-0 transition-all duration-300',
                          idx < currentStep ? 'bg-primary' : 'bg-muted',
                        )}
                      />
                    )}

                    {/* Icon Circle */}
                    <div
                      className={cn(
                        'relative z-10 flex h-9 w-9 items-center justify-center rounded-full text-xs font-medium transition-all shadow-2xs',
                        isCurrent
                          ? 'bg-primary text-primary-foreground ring-4 ring-primary/20 scale-110 font-bold'
                          : isDone
                            ? 'bg-primary text-primary-foreground'
                            : 'bg-muted text-muted-foreground border border-border',
                      )}
                    >
                      {isDone && !isCurrent ? <Check className="h-4 w-4 stroke-[3]" /> : <Icon className="h-4 w-4" />}
                    </div>

                    {/* Step label */}
                    <div className="mt-2.5">
                      <span
                        className={cn(
                          'text-xs font-medium block',
                          isCurrent
                            ? 'text-primary font-bold'
                            : isDone
                              ? 'text-foreground'
                              : 'text-muted-foreground',
                        )}
                      >
                        {step.label}
                      </span>
                    </div>
                  </div>
                )
              })}
            </div>
          )}
        </div>

        {/* Grid 7:5 Golden Ratio Layout */}
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
          {/* CỘT TRÁI (7 COLS): Sản phẩm trong kiện & Ghi chú */}
          <div className="lg:col-span-7 space-y-6">
            {/* Card Danh sách sản phẩm */}
            <div className="rounded-2xl border border-border/80 bg-card overflow-hidden shadow-xs">
              <div className="flex items-center justify-between border-b border-border/60 bg-muted/20 px-5 py-3.5">
                <span className="font-bold text-sm text-foreground flex items-center gap-2">
                  <Package className="h-4 w-4 text-primary" />
                  Sản phẩm trong kiện ({data.items.length} đầu sách)
                </span>
                <span className="text-xs text-muted-foreground font-semibold">
                  Tổng {totalQuantity} cuốn
                </span>
              </div>

              {/* Danh sách từng cuốn sách với ảnh bìa thật 3:4 */}
              <div className="divide-y divide-border/60">
                {data.items.map((item, index) => (
                  <div
                    key={`${item.bookId ?? item.bookTitle}-${index}`}
                    className="flex items-center gap-3.5 sm:gap-4 p-4 hover:bg-muted/15 transition-colors"
                  >
                    {/* Bìa sách 3:4 với viền bo góc */}
                    <Link
                      to={item.bookId ? `/books/${item.bookId}` : '#'}
                      className="relative h-20 w-15 shrink-0 overflow-hidden rounded-xl border border-border/70 bg-muted/60 shadow-2xs block group"
                      title={item.bookTitle}
                    >
                      <ImageWithFallback
                        src={item.imageUrl}
                        alt={item.bookTitle}
                        className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-105"
                        fallback={<Package className="h-6 w-6 m-auto text-muted-foreground/60" />}
                      />
                    </Link>

                    {/* Chi tiết sản phẩm */}
                    <div className="flex-1 min-w-0 space-y-1">
                      {item.bookId ? (
                        <Link
                          to={`/books/${item.bookId}`}
                          className="font-bold text-sm text-foreground hover:text-primary transition-colors line-clamp-2 leading-snug"
                        >
                          {item.bookTitle}
                        </Link>
                      ) : (
                        <p className="font-bold text-sm text-foreground line-clamp-2 leading-snug">
                          {item.bookTitle}
                        </p>
                      )}

                      <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted-foreground">
                        <span>Đơn giá: <strong className="text-foreground">{formatCurrency(item.unitPrice)}</strong></span>
                        <span>•</span>
                        <span>Số lượng: <strong className="text-foreground font-bold">x{item.quantity}</strong></span>
                      </div>
                    </div>

                    {/* Thành tiền */}
                    <div className="text-right shrink-0">
                      <span className="font-bold text-sm sm:text-base text-primary block">
                        {formatCurrency(item.subtotal)}
                      </span>
                    </div>
                  </div>
                ))}
              </div>

              {/* Tóm tắt chi phí kiện hàng */}
              <div className="p-4 bg-muted/20 border-t border-border/60 space-y-2 text-xs">
                <div className="flex justify-between text-muted-foreground">
                  <span>Tiền hàng ({totalQuantity} cuốn)</span>
                  <span className="font-medium text-foreground">{formatCurrency(data.subtotal)}</span>
                </div>
                <div className="flex justify-between text-muted-foreground">
                  <span>Phí vận chuyển</span>
                  <span className="font-medium text-foreground">
                    {shippingFee > 0 ? formatCurrency(shippingFee) : 'Miễn phí'}
                  </span>
                </div>
                {shippingDiscount > 0 && (
                  <div className="flex justify-between text-emerald-600 font-medium">
                    <span>Miễn phí vận chuyển (Voucher)</span>
                    <span>-{formatCurrency(shippingDiscount)}</span>
                  </div>
                )}
                {discount > 0 && (
                  <div className="flex justify-between text-emerald-600 font-medium">
                    <span>Giảm giá khuyến mãi (Voucher)</span>
                    <span>-{formatCurrency(discount)}</span>
                  </div>
                )}
                <div className="flex justify-between text-sm sm:text-base font-extrabold text-foreground pt-2 border-t border-border/60">
                  <span>Tổng tiền thanh toán</span>
                  <span className="text-primary">{formatCurrency(data.totalAmount)}</span>
                </div>
              </div>
            </div>

            {/* Ghi chú đơn hàng nếu có */}
            {data.note && (
              <div className="rounded-2xl border border-border/80 bg-card p-4 space-y-2 shadow-2xs">
                <span className="text-xs font-bold uppercase tracking-wider text-muted-foreground flex items-center gap-1.5">
                  <FileText className="h-3.5 w-3.5 text-primary" /> Ghi chú từ khách hàng
                </span>
                <p className="text-xs sm:text-sm text-foreground bg-muted/30 p-3 rounded-xl leading-relaxed italic">
                  "{data.note}"
                </p>
              </div>
            )}

            {/* Ghi chú nội bộ của nhân viên — kênh bàn giao giữa các ca. */}
            <OrderInternalNotesPanel orderId={data.id} />
          </div>

          {/* CỘT PHẢI (5 COLS): Thông tin giao nhận & Phương thức thanh toán */}
          <div className="lg:col-span-5 space-y-6">
            {/* Card 1: Thông tin người nhận & Địa chỉ */}
            <div className="rounded-2xl border-2 border-primary/20 bg-card p-5 space-y-4 shadow-xs">
              <div className="flex items-center justify-between border-b border-border/60 pb-3">
                <h3 className="text-sm font-bold text-foreground flex items-center gap-2">
                  <MapPin className="h-4 w-4 text-primary" /> Thông tin giao nhận
                </h3>
                <AdminButton
                  variant="ghost"
                  size="sm"
                  onClick={handleCopyAddress}
                  className="h-7 px-2 text-xs text-muted-foreground hover:text-foreground gap-1 rounded-lg"
                  title="Sao chép họ tên, SĐT và địa chỉ"
                >
                  {copiedAddress ? (
                    <>
                      <Check className="h-3.5 w-3.5 text-emerald-600" />
                      <span className="text-emerald-600 font-semibold">Đã chép</span>
                    </>
                  ) : (
                    <>
                      <Copy className="h-3.5 w-3.5" />
                      <span>Sao chép</span>
                    </>
                  )}
                </AdminButton>
              </div>

              <div className="space-y-3.5 text-xs">
                {/* Người nhận */}
                <div className="flex items-start gap-3">
                  <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-xl bg-muted/60 text-muted-foreground">
                    <User className="h-4 w-4" />
                  </span>
                  <div>
                    <span className="text-[11px] text-muted-foreground block">Người nhận hàng</span>
                    <span className="font-bold text-sm text-foreground">{data.shippingName}</span>
                  </div>
                </div>

                {/* Số điện thoại */}
                <div className="flex items-start gap-3">
                  <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-xl bg-muted/60 text-muted-foreground">
                    <Phone className="h-4 w-4" />
                  </span>
                  <div className="flex-1">
                    <span className="text-[11px] text-muted-foreground block">Số điện thoại liên hệ</span>
                    <div className="flex items-center gap-2 mt-0.5">
                      <a
                        href={`tel:${data.shippingPhone}`}
                        className="font-bold text-sm text-primary hover:underline"
                        title="Bấm để gọi"
                      >
                        {data.shippingPhone}
                      </a>
                      <button
                        type="button"
                        onClick={handleCopyPhone}
                        className="text-muted-foreground hover:text-foreground p-0.5 cursor-pointer"
                        title="Sao chép SĐT"
                      >
                        {copiedPhone ? <Check className="h-3 w-3 text-emerald-600" /> : <Copy className="h-3 w-3" />}
                      </button>
                    </div>
                  </div>
                </div>

                {/* Địa chỉ nhận hàng */}
                <div className="flex items-start gap-3">
                  <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-xl bg-muted/60 text-muted-foreground">
                    <MapPin className="h-4 w-4" />
                  </span>
                  <div>
                    <span className="text-[11px] text-muted-foreground block">Địa chỉ nhận hàng</span>
                    <p className="font-medium text-foreground leading-relaxed mt-0.5">
                      {data.shippingAddress}
                    </p>
                  </div>
                </div>
              </div>
            </div>

            {/* Card 2: Phương thức thanh toán & Nút mở Popup QR */}
            <div className="rounded-2xl border border-border/80 bg-card p-5 space-y-4 shadow-xs">
              <h3 className="text-sm font-bold text-foreground flex items-center gap-2 border-b border-border/60 pb-3">
                <CreditCard className="h-4 w-4 text-primary" /> Phương thức thanh toán
              </h3>

              <div className="space-y-3">
                <div className="flex items-center justify-between text-xs">
                  <span className="text-muted-foreground">Hình thức:</span>
                  <span className="font-bold text-foreground">
                    {data.paymentMethod === 'BANK_TRANSFER' ? 'Chuyển khoản VietQR' : 'Thanh toán COD'}
                  </span>
                </div>

                <div className="flex items-center justify-between text-xs">
                  <span className="text-muted-foreground">Trạng thái:</span>
                  <span className="font-bold text-foreground">
                    {isDelivered
                      ? 'Đã thu tiền'
                      : data.paymentMethod === 'BANK_TRANSFER'
                        ? 'Chờ đối soát chuyển khoản'
                        : 'Thu tiền khi giao hàng'}
                  </span>
                </div>

                {/* Nút mở Popup VietQR Sacombank (nếu là chuyển khoản) */}
                {data.paymentMethod === 'BANK_TRANSFER' && (
                  <div className="pt-2">
                    <AdminButton
                      variant="outline"
                      onClick={() => setQrOpen(true)}
                      className="w-full gap-2 border-blue-500/30 text-blue-600 dark:text-blue-400 hover:bg-blue-500/10 rounded-xl font-semibold"
                    >
                      <QrCode className="h-4 w-4" />
                      Xem mã VietQR Sacombank & Cú pháp
                    </AdminButton>
                  </div>
                )}
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Popup Modal hiển thị VietQR Sacombank */}
      <Dialog
        open={qrOpen}
        onClose={() => setQrOpen(false)}
        title={`Mã VietQR Sacombank — Đơn #${data.orderNumber}`}
      >
        <div className="space-y-4 pt-2">
          <SacombankPaymentCard
            amount={data.totalAmount}
            orderNumber={data.orderNumber}
            layout="vertical"
            hideHeader={true}
            className="text-xs shadow-none border-0 p-0"
          />
        </div>
      </Dialog>

      {/* Dialog xác nhận huỷ đơn */}
      <ConfirmDialog
        open={cancelOpen}
        onClose={() => setCancelOpen(false)}
        title="Xác nhận huỷ đơn hàng?"
        description={`Bạn có chắc muốn huỷ đơn hàng #${data.orderNumber}? Tồn kho của các sản phẩm sẽ được tự động hoàn lại.`}
        confirmLabel="Huỷ đơn ngay"
        destructive
        loading={updateStatus.isPending}
        onConfirm={() =>
          updateStatus.mutate('CANCELLED', {
            onSettled: () => setCancelOpen(false),
          })
        }
      />
    </>
  )
}
