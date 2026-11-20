import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  ArrowLeft,
  BookOpen,
  Calendar,
  CheckCircle2,
  Clock,
  Copy,
  CreditCard,
  FileText,
  HelpCircle,
  MapPin,
  Package,
  PackageCheck,
  Phone,
  Printer,
  QrCode,
  ShieldCheck,
  ShoppingCart,
  Star,
  Truck,
  User,
  XCircle,
} from 'lucide-react'
import { ordersApi } from '@/api/orders.ts'
import { cartApi } from '@/api/cart.ts'
import { errorMessage } from '@/api/client.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { formatCurrency, formatDateTime } from '@/lib/format.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { Button } from '@/features/shared/ui/Button.tsx'
import { ConfirmDialog } from '@/features/shared/ui/ConfirmDialog.tsx'
import { CopyButton } from '@/features/shared/ui/CopyButton.tsx'
import { Dialog } from '@/features/shared/ui/Dialog.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { PageSpinner } from '@/features/shared/ui/Spinner.tsx'
import { StatusBadge } from '@/features/shared/ui/StatusBadge.tsx'
import { ImageWithFallback } from '@/features/shared/ui/ImageWithFallback.tsx'
import { SacombankPaymentCard } from '@/features/orders/components/SacombankPaymentCard.tsx'
import { cn } from '@/lib/utils.ts'

const ORDER_STEPS = [
  { key: 'PENDING', label: '1. Đặt hàng', desc: 'Đã nhận đơn', icon: Clock },
  { key: 'CONFIRMED', label: '2. Xác nhận', desc: 'Đang đóng gói', icon: FileText },
  { key: 'SHIPPING', label: '3. Đang giao', desc: 'Đơn vị vận chuyển', icon: Truck },
  { key: 'DELIVERED', label: '4. Đã nhận', desc: 'Giao thành công', icon: PackageCheck },
]

function getStepIndex(status: string): number {
  switch (status) {
    case 'PENDING':
      return 0
    case 'CONFIRMED':
      return 1
    case 'SHIPPING':
      return 2
    case 'DELIVERED':
      return 3
    default:
      return -1
  }
}

/**
 * Trang Chi Tiết Đơn Hàng Chuẩn E-Commerce Cao Cấp (Redesign 2026):
 * - Tối ưu hoá không gian: Gộp Tóm tắt thanh toán và QR vào 1 card tinh gọn
 * - Mã VietQR Sacombank mở bằng Popup Dialog thông minh, không tràn layout hay gây nhiễu
 * - Nổi bật hàng đầu: Thẻ Thông tin & Địa chỉ giao hàng đầy đủ, to rõ, có nút sao chép và gọi điện
 * - Danh sách sách có ảnh bìa thật 3:4, liên kết xem chi tiết và nút đánh giá
 * - Dynamic Progress Stepper trực quan và các lối tắt: In hoá đơn, Mua lại đơn (Reorder), Huỷ đơn
 */
export function OrderDetailPage() {
  const { id = '' } = useParams()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const toast = useToast()
  const [confirmOpen, setConfirmOpen] = useState(false)
  const [qrModalOpen, setQrModalOpen] = useState(false)
  const [reordering, setReordering] = useState(false)

  const order = useQuery({
    queryKey: queryKeys.myOrder(id),
    queryFn: () => ordersApi.myOrder(id),
    enabled: Boolean(id),
  })

  const cancel = useMutation({
    mutationFn: () => ordersApi.cancel(id),
    onSuccess: () => {
      toast.success('Đã huỷ đơn hàng thành công')
      setConfirmOpen(false)
      void queryClient.invalidateQueries({ queryKey: queryKeys.myOrder(id) })
      void queryClient.invalidateQueries({ queryKey: ['orders', 'me'] })
    },
    onError: (error) => {
      setConfirmOpen(false)
      toast.error('Không thể huỷ đơn hàng', errorMessage(error))
    },
  })

  if (order.isLoading) return <PageSpinner label="Đang tải chi tiết đơn hàng…" />
  if (order.isError || !order.data) return <ErrorState error={order.error} onRetry={() => order.refetch()} />

  const data = order.data
  const canCancel = data.status === 'PENDING' || data.status === 'CONFIRMED'
  const isCancelled = data.status === 'CANCELLED'
  const isDelivered = data.status === 'DELIVERED'
  const currentStep = getStepIndex(data.status)

  // Tính toán chi phí — `discountAmount` gồm cả phần miễn phí ship nên tách riêng để
  // dòng "mã miễn phí vận chuyển" không bị tính trùng.
  const shippingFee = data.shippingFee ?? 0
  const shippingDiscount = data.shippingDiscount ?? 0
  const discount = Math.max((data.discountAmount ?? 0) - shippingDiscount, 0)

  // Mua lại đơn hàng (Reorder)
  const handleReorder = async () => {
    setReordering(true)
    try {
      for (const item of data.items) {
        if (item.bookId) {
          await cartApi.add({ bookId: item.bookId, quantity: item.quantity })
        }
      }
      toast.success('Đã thêm toàn bộ sản phẩm của đơn vào giỏ hàng!')
      void queryClient.invalidateQueries({ queryKey: queryKeys.cart })
      window.dispatchEvent(new CustomEvent('open-cart-drawer'))
    } catch (err) {
      toast.error('Có lỗi khi thêm lại sản phẩm vào giỏ', errorMessage(err))
    } finally {
      setReordering(false)
    }
  }

  // In đơn hàng
  const handlePrint = () => {
    window.print()
  }

  // Sao chép số điện thoại
  const handleCopyPhone = () => {
    navigator.clipboard.writeText(data.shippingPhone).then(() => {
      toast.success('Đã sao chép số điện thoại người nhận!')
    })
  }

  return (
    <div className="space-y-6 max-w-6xl mx-auto pb-12">
      {/* 1. Thanh điều hướng & Thao tác nhanh */}
      <div className="flex flex-wrap items-center justify-between gap-3 print:hidden">
        <Button
          variant="ghost"
          size="sm"
          onClick={() => navigate('/orders')}
          className="gap-2 text-muted-foreground hover:text-foreground -ml-2 rounded-xl cursor-pointer"
        >
          <ArrowLeft className="h-4 w-4" />
          <span>Danh sách đơn hàng</span>
        </Button>

        <div className="flex items-center gap-2">
          {/* In đơn hàng */}
          <Button
            variant="outline"
            size="sm"
            onClick={handlePrint}
            className="rounded-xl gap-1.5 text-xs font-semibold cursor-pointer"
            title="In chi tiết đơn hàng"
          >
            <Printer className="h-3.5 w-3.5" />
            <span className="hidden sm:inline">In hoá đơn</span>
          </Button>

          {/* Mua lại đơn này */}
          <Button
            variant="outline"
            size="sm"
            onClick={handleReorder}
            disabled={reordering}
            className="rounded-xl gap-1.5 text-xs font-semibold cursor-pointer"
          >
            <ShoppingCart className="h-3.5 w-3.5" />
            <span>{reordering ? 'Đang thêm…' : 'Mua lại'}</span>
          </Button>

          {/* Nút Huỷ đơn hàng */}
          {canCancel && (
            <Button
              variant="destructive"
              size="sm"
              onClick={() => setConfirmOpen(true)}
              className="rounded-xl text-xs font-semibold cursor-pointer"
            >
              Huỷ đơn
            </Button>
          )}
        </div>
      </div>

      {/* 2. Tiêu đề đơn hàng & Badge trạng thái */}
      <div className="rounded-2xl border border-border/80 bg-card p-5 sm:p-6 shadow-xs space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border/60 pb-4">
          <div className="space-y-1">
            <div className="flex items-center gap-2.5 flex-wrap">
              <h1 className="text-xl sm:text-2xl font-black tracking-tight text-foreground font-mono">
                Đơn hàng #{data.orderNumber}
              </h1>
              <CopyButton value={data.orderNumber} label="Sao chép mã đơn hàng" />
              <StatusBadge status={data.status} />
            </div>
            <p className="text-xs text-muted-foreground flex items-center gap-1.5">
              <Calendar className="h-3.5 w-3.5" />
              <span>Thời gian đặt hàng:</span>
              <strong className="text-foreground font-semibold">{formatDateTime(data.createdAt)}</strong>
            </p>
          </div>

          <div className="text-left sm:text-right">
            <span className="text-xs text-muted-foreground block">Tổng tiền thanh toán</span>
            <span className="text-xl sm:text-2xl font-black text-primary tracking-tight">
              {formatCurrency(data.totalAmount)}
            </span>
          </div>
        </div>

        {/* 3. Tiến trình vận chuyển (Dynamic Stepper) */}
        {isCancelled ? (
          <div className="flex items-center gap-3.5 rounded-2xl bg-destructive/10 p-4 text-destructive border border-destructive/20">
            <XCircle className="h-6 w-6 shrink-0" />
            <div>
              <p className="font-bold text-sm">Đơn hàng này đã được huỷ bỏ</p>
              <p className="text-xs text-muted-foreground mt-0.5">
                Nếu bạn cần đặt lại hoặc có thắc mắc về số tiền thanh toán, vui lòng liên hệ bộ phận hỗ trợ khách hàng.
              </p>
            </div>
          </div>
        ) : (
          <div className="py-2">
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-4 sm:gap-2 relative">
              {ORDER_STEPS.map((step, idx) => {
                const Icon = step.icon
                const isDone = idx <= currentStep
                const isCurrent = idx === currentStep

                return (
                  <div key={step.key} className="flex flex-col items-center text-center relative group">
                    {/* Connecting Line (desktop) */}
                    {idx < ORDER_STEPS.length - 1 && (
                      <div
                        className={cn(
                          'hidden sm:block absolute top-4.5 left-1/2 w-full h-1 -z-0 transition-all duration-500',
                          idx < currentStep ? 'bg-primary' : 'bg-muted',
                        )}
                      />
                    )}

                    {/* Step Icon Node */}
                    <div
                      className={cn(
                        'relative z-10 flex h-9 w-9 sm:h-10 sm:w-10 items-center justify-center rounded-full text-xs font-bold transition-all shadow-xs',
                        isCurrent
                          ? 'bg-primary text-primary-foreground ring-4 ring-primary/20 scale-110 shadow-md shadow-primary/30'
                          : isDone
                            ? 'bg-primary text-primary-foreground'
                            : 'bg-muted text-muted-foreground border border-border/80',
                      )}
                    >
                      {isDone && !isCurrent ? (
                        <CheckCircle2 className="h-5 w-5" />
                      ) : (
                        <Icon className="h-4 w-4 sm:h-5 sm:w-5" />
                      )}
                    </div>

                    {/* Label & Description */}
                    <div className="mt-2.5 space-y-0.5">
                      <span
                        className={cn(
                          'text-xs font-bold block',
                          isCurrent
                            ? 'text-primary'
                            : isDone
                              ? 'text-foreground'
                              : 'text-muted-foreground',
                        )}
                      >
                        {step.label}
                      </span>
                      <span className="text-[10px] text-muted-foreground block font-medium">
                        {step.desc}
                      </span>
                    </div>
                  </div>
                )
              })}
            </div>
          </div>
        )}
      </div>

      {/* 4. Khối nội dung chính: Bố cục 2 Cột Tỷ lệ vàng (7 : 5) */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        {/* CỘT TRÁI (7 cols): Thông tin nhận hàng (Nổi bật) & Danh sách sản phẩm */}
        <div className="lg:col-span-7 space-y-6">
          {/* Card 1: Thông tin & Địa chỉ giao hàng (Trọng tâm trải nghiệm) */}
          <div className="rounded-2xl border-2 border-primary/20 bg-gradient-to-br from-card via-card to-primary/[0.03] p-5 sm:p-6 space-y-4 shadow-xs">
            {/* Header thông tin nhận hàng */}
            <div className="flex flex-wrap items-center justify-between gap-2 border-b border-border/60 pb-3.5">
              <div className="flex items-center gap-2.5">
                <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-primary text-primary-foreground shadow-xs">
                  <MapPin className="h-5 w-5" />
                </span>
                <div>
                  <h3 className="text-sm sm:text-base font-bold text-foreground">
                    Thông tin giao nhận & Địa chỉ nhận hàng
                  </h3>
                  <p className="text-[11px] text-muted-foreground">
                    Đơn hàng được vận chuyển và đảm bảo bởi Novera Express
                  </p>
                </div>
              </div>
              <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 px-3 py-1 text-xs font-bold border border-emerald-500/20">
                <Truck className="h-3.5 w-3.5" />
                Freeship Toàn Quốc
              </span>
            </div>

            {/* Recipient Details: Người nhận & Số điện thoại */}
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
              {/* Họ tên người nhận */}
              <div className="rounded-xl border border-border/70 bg-muted/20 p-3.5 space-y-1">
                <span className="text-[11px] text-muted-foreground font-medium flex items-center gap-1.5">
                  <User className="h-3.5 w-3.5 text-primary" />
                  Họ và tên người nhận
                </span>
                <p className="text-sm font-bold text-foreground">
                  {data.shippingName}
                </p>
              </div>

              {/* Số điện thoại */}
              <div className="rounded-xl border border-border/70 bg-muted/20 p-3.5 space-y-1">
                <span className="text-[11px] text-muted-foreground font-medium flex items-center gap-1.5">
                  <Phone className="h-3.5 w-3.5 text-primary" />
                  Số điện thoại liên hệ
                </span>
                <div className="flex items-center justify-between">
                  <a
                    href={`tel:${data.shippingPhone}`}
                    className="text-sm font-bold text-primary hover:underline"
                    title="Bấm để gọi"
                  >
                    {data.shippingPhone}
                  </a>
                  <button
                    type="button"
                    onClick={handleCopyPhone}
                    className="text-[11px] text-muted-foreground hover:text-foreground flex items-center gap-1 px-2 py-0.5 rounded-md hover:bg-muted transition-colors cursor-pointer border border-border/40"
                    title="Sao chép số điện thoại"
                  >
                    <Copy className="h-3 w-3" />
                    <span>Sao chép</span>
                  </button>
                </div>
              </div>
            </div>

            {/* Địa chỉ giao hàng chi tiết */}
            <div className="rounded-xl border border-border/70 bg-muted/20 p-3.5 space-y-1.5">
              <span className="text-[11px] text-muted-foreground font-medium flex items-center gap-1.5">
                <MapPin className="h-3.5 w-3.5 text-primary" />
                Địa chỉ nhận sách chi tiết
              </span>
              <p className="text-sm font-semibold text-foreground leading-relaxed">
                {data.shippingAddress}
              </p>
            </div>

            {/* Ghi chú tài xế & Thời gian dự kiến */}
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2.5 pt-1 text-xs text-muted-foreground border-t border-border/40">
              <div className="flex items-center gap-1.5">
                <Clock className="h-3.5 w-3.5 text-primary shrink-0" />
                <span>Thời gian giao dự kiến: <strong className="text-foreground">2 – 3 ngày làm việc</strong></span>
              </div>
              {data.note && (
                <div className="flex items-center gap-1.5 text-amber-800 dark:text-amber-300 bg-amber-500/10 px-2.5 py-1 rounded-lg border border-amber-500/20 max-w-full">
                  <FileText className="h-3.5 w-3.5 text-amber-600 dark:text-amber-400 shrink-0" />
                  <span className="font-semibold text-[11px] shrink-0">Ghi chú:</span>
                  <span className="italic truncate text-[11px]">&ldquo;{data.note}&rdquo;</span>
                </div>
              )}
            </div>
          </div>

          {/* Card 2: Danh sách sản phẩm trong kiện hàng */}
          <div className="rounded-2xl border border-border/80 bg-card overflow-hidden shadow-xs">
            <div className="flex items-center justify-between border-b border-border/60 bg-muted/20 px-5 py-3.5">
              <span className="font-bold text-sm text-foreground flex items-center gap-2">
                <Package className="h-4 w-4 text-primary" />
                Kiện hàng ({data.items.length} đầu sách)
              </span>
              <span className="text-xs text-muted-foreground font-semibold">
                Tổng {data.items.reduce((s, i) => s + i.quantity, 0)} cuốn
              </span>
            </div>

            {/* Danh sách từng cuốn sách với ảnh bìa thật */}
            <div className="divide-y divide-border/60">
              {data.items.map((item, index) => (
                <div
                  key={`${item.bookId ?? item.bookTitle}-${index}`}
                  className="flex items-center gap-3.5 sm:gap-4 p-4 hover:bg-muted/15 transition-colors"
                >
                  {/* Bìa sách 3:4 với viền bo góc và bóng đổ */}
                  <Link
                    to={item.bookId ? `/books/${item.bookId}` : '#'}
                    className="relative h-20 sm:h-22 w-15 sm:w-16 shrink-0 overflow-hidden rounded-xl border border-border/70 bg-muted/60 shadow-xs block group"
                  >
                    <ImageWithFallback
                      src={item.imageUrl}
                      alt={item.bookTitle}
                      className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-105"
                      fallback={<BookOpen className="h-6 w-6 m-auto text-muted-foreground/60" />}
                    />
                  </Link>

                  {/* Thông tin sách */}
                  <div className="flex-1 min-w-0 space-y-1">
                    {item.bookId ? (
                      <Link
                        to={`/books/${item.bookId}`}
                        className="font-bold text-xs sm:text-sm text-foreground hover:text-primary transition-colors line-clamp-2 leading-snug"
                        title={item.bookTitle}
                      >
                        {item.bookTitle}
                      </Link>
                    ) : (
                      <p className="font-bold text-xs sm:text-sm text-foreground line-clamp-2 leading-snug">
                        {item.bookTitle}
                      </p>
                    )}

                    <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted-foreground">
                      <span>Đơn giá: <strong className="text-foreground">{formatCurrency(item.unitPrice)}</strong></span>
                      <span>•</span>
                      <span>Số lượng: <strong className="text-foreground font-bold">x{item.quantity}</strong></span>
                    </div>

                    {/* Nút đánh giá nếu đơn đã giao thành công */}
                    {isDelivered && item.bookId && (
                      <div className="pt-1">
                        <Link
                          to={`/books/${item.bookId}#reviews`}
                          className="inline-flex items-center gap-1 text-[11px] font-semibold text-amber-600 dark:text-amber-400 hover:underline"
                        >
                          <Star className="h-3 w-3 fill-amber-500 text-amber-500" />
                          <span>Viết đánh giá cho cuốn sách này</span>
                        </Link>
                      </div>
                    )}
                  </div>

                  {/* Thành tiền */}
                  <div className="text-right shrink-0">
                    <span className="font-black text-sm sm:text-base text-primary block">
                      {formatCurrency(item.subtotal)}
                    </span>
                  </div>
                </div>
              ))}
            </div>
          </div>
        </div>

        {/* CỘT PHẢI (5 cols - Sticky): Tóm tắt thanh toán gộp chung QR & Hỗ trợ */}
        <div className="lg:col-span-5 space-y-6 lg:sticky lg:top-20">
          {/* Card: Tóm tắt thanh toán & Phương thức Gộp Chung */}
          <div className="rounded-2xl border border-border/80 bg-card p-5 space-y-4 shadow-xs">
            <h3 className="text-sm font-bold text-foreground border-b border-border/60 pb-3 flex items-center gap-2">
              <CreditCard className="h-4 w-4 text-primary" />
              Tóm tắt thanh toán
            </h3>

            {/* Chi tiết tài chính */}
            <div className="space-y-2.5 text-xs">
              <div className="flex items-center justify-between text-muted-foreground">
                <span>Tạm tính tiền hàng:</span>
                <span className="font-semibold text-foreground">{formatCurrency(data.subtotal)}</span>
              </div>

              <div className="flex items-center justify-between text-muted-foreground">
                <span className="flex items-center gap-1">
                  <Truck className="h-3.5 w-3.5 text-emerald-500" />
                  Phí vận chuyển:
                </span>
                <span
                  className={cn(
                    'font-semibold',
                    shippingFee > 0
                      ? 'text-foreground'
                      : 'text-emerald-600 dark:text-emerald-400',
                  )}
                >
                  {shippingFee > 0 ? formatCurrency(shippingFee) : 'Miễn phí (0 ₫)'}
                </span>
              </div>

              {shippingDiscount > 0 && (
                <div className="flex items-center justify-between text-muted-foreground">
                  <span className="flex items-center gap-1 text-primary">
                    Mã miễn phí vận chuyển:
                  </span>
                  <span className="font-bold text-rose-600">-{formatCurrency(shippingDiscount)}</span>
                </div>
              )}

              {discount > 0 && (
                <div className="flex items-center justify-between text-muted-foreground">
                  <span className="flex items-center gap-1 text-primary">
                    Giảm giá voucher {data.voucherCode ? `(${data.voucherCode})` : ''}:
                  </span>
                  <span className="font-bold text-rose-600">
                    -{formatCurrency(discount)}
                  </span>
                </div>
              )}

              <div className="border-t border-border/60 pt-3 flex items-baseline justify-between gap-3">
                <div className="min-w-0">
                  <span className="font-bold text-sm text-foreground block">Tổng thanh toán:</span>
                  <span className="text-[11px] text-muted-foreground">(Đã bao gồm VAT nếu có)</span>
                </div>
                <span className="shrink-0 text-right text-xl font-black text-primary tracking-tight sm:text-2xl">
                  {formatCurrency(data.totalAmount)}
                </span>
              </div>
            </div>

            {/* Gộp Phương thức thanh toán & Nút mở Popup QR */}
            <div className="rounded-xl border border-border/70 bg-muted/30 p-3.5 space-y-2.5">
              <div className="flex items-start justify-between gap-3">
                <span className="shrink-0 text-[11px] text-muted-foreground font-medium">Hình thức:</span>
                <span className="min-w-0 text-right font-bold text-xs text-foreground">
                  {data.paymentMethod === 'BANK_TRANSFER' ? 'Chuyển khoản VietQR' : 'Tiền mặt khi nhận hàng (COD)'}
                </span>
              </div>

              {/* Nếu là Chuyển khoản ngân hàng Sacombank */}
              {data.paymentMethod === 'BANK_TRANSFER' && !isCancelled && (
                <div className="space-y-2 pt-1 border-t border-border/50">
                  <Button
                    type="button"
                    onClick={() => setQrModalOpen(true)}
                    className="w-full gap-2 rounded-xl bg-gradient-to-r from-blue-600 via-indigo-600 to-primary text-white font-bold text-xs h-10 shadow-md hover:opacity-95 cursor-pointer"
                  >
                    <QrCode className="h-4 w-4" />
                    <span>Mở mã VietQR thanh toán</span>
                  </Button>
                  <p className="text-[10px] text-muted-foreground text-center">
                    Quét mã QR từ bất kỳ app ngân hàng nào (Sacombank, Vietcombank, MB,...)
                  </p>
                </div>
              )}

              {/* Nếu là COD */}
              {data.paymentMethod !== 'BANK_TRANSFER' && (
                <p className="text-[11px] text-muted-foreground leading-relaxed pt-1 border-t border-border/50">
                  Quý khách vui lòng chuẩn bị số tiền mặt tương ứng khi nhân viên giao hàng đến.
                </p>
              )}
            </div>

            <div className="rounded-xl bg-muted/40 p-2.5 text-[11px] text-muted-foreground flex items-center gap-2">
              <ShieldCheck className="h-4 w-4 text-primary shrink-0" />
              <span>Giao dịch được bảo vệ và xác nhận chính chủ bởi Novera</span>
            </div>
          </div>

          {/* Card: Cam kết & Hỗ trợ độc giả */}
          <div className="rounded-2xl border border-border/60 bg-muted/20 p-4 space-y-2.5 text-xs">
            <div className="flex items-center gap-2 text-foreground font-bold">
              <HelpCircle className="h-4 w-4 text-primary" />
              <span>Cần trợ giúp về đơn hàng này?</span>
            </div>
            <p className="text-muted-foreground text-[11px] leading-relaxed">
              Mọi ấn phẩm tại Novera đều được hỗ trợ đổi trả trong vòng 7 ngày nếu có lỗi in ấn hoặc hư hại khi vận chuyển.
            </p>
            <div className="pt-1 flex items-center justify-between text-[11px] font-semibold text-primary">
              <Link to="/ai?prompt=Tôi%20cần%20hỗ%20trợ%20về%20đơn%20hàng" className="hover:underline flex items-center gap-1">
                <span>Hỏi AI Hỗ Trợ</span>
                &rarr;
              </Link>
              <span className="text-muted-foreground font-normal">Hotline: 1900-8888</span>
            </div>
          </div>
        </div>
      </div>

      {/* 5. Modal Popup VietQR Sacombank (Không tràn layout, gọn gàng sang trọng) */}
      <Dialog
        open={qrModalOpen}
        onClose={() => setQrModalOpen(false)}
        title="Mã VietQR Thanh Toán Sacombank"
        description={`Quét mã QR từ ứng dụng ngân hàng của bạn để hoàn tất thanh toán đơn hàng #${data.orderNumber}`}
        className="max-w-xl rounded-3xl p-5 sm:p-6"
      >
        <div className="space-y-4 pt-1">
          <SacombankPaymentCard
            amount={data.totalAmount}
            orderNumber={data.orderNumber}
            layout="vertical"
            hideHeader={true}
            className="shadow-none border-0 p-0 bg-transparent"
          />
          <div className="border-t border-border/60 pt-3 flex justify-end">
            <Button
              variant="outline"
              size="sm"
              onClick={() => setQrModalOpen(false)}
              className="rounded-xl px-4 text-xs font-semibold cursor-pointer"
            >
              Đã hiểu & Đóng
            </Button>
          </div>
        </div>
      </Dialog>

      {/* 6. Dialog xác nhận huỷ đơn */}
      <ConfirmDialog
        open={confirmOpen}
        onClose={() => setConfirmOpen(false)}
        title="Xác nhận huỷ đơn hàng?"
        description={`Bạn có chắc chắn muốn huỷ đơn hàng #${data.orderNumber}? Hành động này sẽ hoàn trả số lượng sách về kho.`}
        confirmLabel="Xác nhận huỷ"
        destructive
        onConfirm={() => cancel.mutate()}
        loading={cancel.isPending}
      />
    </div>
  )
}
