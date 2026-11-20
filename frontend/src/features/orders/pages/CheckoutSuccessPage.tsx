import { Link, useLocation, useParams, useSearchParams } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { ArrowRight, CheckCircle2, PackageCheck, PartyPopper, QrCode, Search } from 'lucide-react'
import { ordersApi } from '@/api/orders.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { formatCurrency, formatDateTime } from '@/lib/format.ts'
import { useAuth } from '@/app/hooks/useAuth.ts'
import { Button } from '@/features/shared/ui/Button.tsx'
import { CopyButton } from '@/features/shared/ui/CopyButton.tsx'
import { EmptyState } from '@/features/shared/ui/EmptyState.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { PageSpinner } from '@/features/shared/ui/Spinner.tsx'
import { StatusBadge } from '@/features/shared/ui/StatusBadge.tsx'
import { ImageWithFallback } from '@/features/shared/ui/ImageWithFallback.tsx'
import { SacombankPaymentCard } from '@/features/orders/components/SacombankPaymentCard.tsx'
import type { OrderResponse } from '@/types/commerce.ts'

/**
 * Trang đặt hàng thành công — xác nhận màn hình xanh sau khi hoàn tất checkout
 * (docs 06 §9): hiển thị mã đơn, trạng thái, thông tin giao hàng và danh sách sản phẩm.
 *
 * <p>Khách vãng lai không có API "đơn của tôi" nên đơn được truyền qua `location.state`.
 * Nếu khách tải lại trang (mất state), hiển thị hướng dẫn tra cứu bằng mã đơn hàng.
 */
export function CheckoutSuccessPage() {
  const { id } = useParams<{ id: string }>()
  const [params] = useSearchParams()
  const orderNumber = params.get('orderNumber')
  const location = useLocation()
  const { user } = useAuth()
  const stateOrder = (location.state as { order?: OrderResponse } | null)?.order ?? null

  const order = useQuery({
    queryKey: queryKeys.myOrder(id ?? ''),
    queryFn: () => ordersApi.myOrder(id as string),
    enabled: !stateOrder && !orderNumber && Boolean(user) && Boolean(id),
  })

  // Mã đơn nằm trên URL → reload vẫn tra được bằng API công khai, kể cả khách vãng lai.
  const trackedOrder = useQuery({
    queryKey: queryKeys.trackedOrder(orderNumber ?? ''),
    queryFn: () => ordersApi.track(orderNumber as string),
    enabled: !stateOrder && Boolean(orderNumber),
  })

  if (!stateOrder && !user && !orderNumber) {
    return (
      <div className="mx-auto max-w-xl space-y-6 py-8">
        <EmptyState
          title="Đơn hàng đã được tạo"
          description="Để xem lại đơn này, vui lòng tra cứu bằng mã đơn hàng trong email xác nhận."
          action={
            <Link to="/orders/track">
              <Button className="h-11 rounded-xl px-6">
                <Search className="mr-2 h-4 w-4" /> Tra cứu đơn hàng
              </Button>
            </Link>
          }
        />
      </div>
    )
  }

  if (!stateOrder && !user && trackedOrder.isLoading) {
    return <PageSpinner label="Đang tải thông tin đơn hàng…" />
  }

  if (!stateOrder && !user && trackedOrder.isError) {
    return (
      <div className="mx-auto max-w-xl py-8">
        <ErrorState
          error={trackedOrder.error ?? new Error('Không tìm thấy đơn hàng')}
          title="Không tìm thấy đơn hàng"
          onRetry={() => trackedOrder.refetch()}
        />
      </div>
    )
  }

  if (!stateOrder && order.isLoading) return <PageSpinner label="Đang tải thông tin đơn hàng…" />

  if (!stateOrder && order.isError) {
    return (
      <div className="mx-auto max-w-xl space-y-6 py-8">
        <EmptyState
          title="Không tìm thấy đơn hàng"
          description="Đơn hàng có thể không tồn tại hoặc bạn không có quyền xem nó."
          action={
            <Button onClick={() => window.history.back()}>Quay lại</Button>
          }
        />
      </div>
    )
  }

  const data = stateOrder ?? trackedOrder.data ?? order.data
  if (!data) {
    const failure = trackedOrder.error ?? order.error ?? new Error('Không có dữ liệu đơn hàng')
    const retry = orderNumber ? () => trackedOrder.refetch() : () => order.refetch()
    return <ErrorState error={failure} title="Lỗi dữ liệu" onRetry={retry} />
  }
  const isGuestOrder = !user

  return (
    <div className="mx-auto max-w-3xl space-y-8 py-6">
      {/* Hero thành công */}
      <div className="relative overflow-hidden rounded-3xl border border-emerald-500/30 bg-gradient-to-br from-emerald-500/10 via-background to-background p-8 text-center shadow-sm">
        <div className="pointer-events-none absolute -top-16 -right-16 h-48 w-48 rounded-full bg-emerald-500/10 blur-3xl" />
        <div className="relative">
          <div className="mx-auto flex h-16 w-16 items-center justify-center rounded-full bg-emerald-500 text-white shadow-lg shadow-emerald-500/30">
            <CheckCircle2 className="h-9 w-9" />
          </div>
          <h1 className="mt-4 flex items-center justify-center gap-2 text-2xl font-extrabold tracking-tight text-foreground">
            Đặt hàng thành công! <PartyPopper className="h-6 w-6 text-amber-400" />
          </h1>
          <p className="mx-auto mt-2 max-w-md text-sm text-muted-foreground">
            Cảm ơn bạn đã tin tưởng NOVERA. Chúng tôi sẽ xác nhận đơn sớm nhất và giao sách đến tận tay bạn.
          </p>

          <div className="mt-5 inline-flex items-center gap-3 rounded-2xl border border-border/70 bg-card px-5 py-3 shadow-2xs">
            <PackageCheck className="h-5 w-5 text-primary" />
            <div className="text-left">
              <p className="text-[10px] font-bold uppercase tracking-wider text-muted-foreground">Mã đơn hàng</p>
              <div className="flex items-center gap-1.5">
                <p className="font-mono text-base font-bold text-foreground">{data.orderNumber}</p>
                <CopyButton value={data.orderNumber} label="Sao chép mã đơn hàng" />
              </div>
            </div>
            <StatusBadge status={data.status} type="order" />
          </div>
        </div>
      </div>

      {/* Thông tin giao hàng */}
      <div className="grid gap-6 md:grid-cols-2">
        <div className="rounded-2xl border bg-card p-5 shadow-2xs space-y-2 text-sm">
          <h3 className="font-bold text-foreground">Thông tin giao hàng</h3>
          <p className="text-muted-foreground">
            <span className="font-semibold text-foreground">{data.shippingName}</span> — {data.shippingPhone}
          </p>
          <p className="text-muted-foreground">{data.shippingAddress}</p>
        </div>

        <div className="rounded-2xl border bg-card p-5 shadow-2xs space-y-2 text-sm">
          <h3 className="font-bold text-foreground">Thời gian & thanh toán</h3>
          <p className="text-muted-foreground">Đặt lúc: {formatDateTime(data.createdAt)}</p>
          <p className="text-muted-foreground">
            Phương thức:{' '}
            {data.paymentMethod === 'BANK_TRANSFER'
              ? <span className="inline-flex items-center gap-1 font-semibold text-blue-600 dark:text-blue-400"><QrCode className="h-3.5 w-3.5" /> Chuyển khoản VietQR Sacombank</span>
              : <span className="font-semibold text-emerald-600 dark:text-emerald-400">Tiền mặt khi nhận hàng (COD)</span>}
          </p>
        </div>
      </div>

      {/* Thẻ thanh toán QR Sacombank nếu là chuyển khoản */}
      {data.paymentMethod === 'BANK_TRANSFER' && (
        <SacombankPaymentCard
          amount={data.totalAmount}
          orderNumber={data.orderNumber}
          layout="horizontal"
        />
      )}

      {/* Danh sách sản phẩm */}
      <div className="rounded-2xl border bg-card p-5 shadow-2xs space-y-3">
        <h3 className="font-bold text-foreground">Chi tiết đơn hàng</h3>
        {data.items.map((item, index) => (
          <div key={index} className="flex items-center gap-3 text-sm border-b pb-3 last:border-0 last:pb-0">
            <div className="h-14 w-11 shrink-0 overflow-hidden rounded border bg-muted">
              <ImageWithFallback src={item.imageUrl ?? null} alt={item.bookTitle} className="h-full w-full object-cover" />
            </div>
            <div className="flex-1 min-w-0">
              <p className="font-semibold line-clamp-1 text-foreground">{item.bookTitle}</p>
              <p className="text-xs text-muted-foreground">x{item.quantity}</p>
            </div>
            <p className="font-bold text-primary shrink-0">{formatCurrency(item.subtotal)}</p>
          </div>
        ))}

        <div className="flex items-baseline justify-between pt-2">
          <span className="text-sm font-bold text-foreground">Tổng thanh toán:</span>
          <span className="text-2xl font-extrabold text-primary tracking-tight">
            {formatCurrency(data.totalAmount)}
          </span>
        </div>
      </div>

      {/* Khách vãng lai: hướng dẫn lưu mã đơn để tra cứu về sau */}
      {isGuestOrder && (
        <div className="rounded-2xl border border-amber-500/30 bg-amber-500/5 p-5 text-sm text-amber-700 dark:text-amber-300">
          <p className="font-semibold">Lưu lại để tra cứu đơn hàng</p>
          <p className="mt-1">
            Bạn chưa đăng nhập — hãy lưu <strong>mã đơn {data.orderNumber}</strong> để tra cứu trạng
            thái đơn bất cứ lúc nào.
          </p>
        </div>
      )}

      {/* CTA */}
      <div className="flex flex-col sm:flex-row items-center justify-center gap-3">
        {isGuestOrder ? (
          <Link to={`/orders/track?orderNumber=${encodeURIComponent(data.orderNumber)}`}>
            <Button variant="outline" className="h-11 rounded-xl px-6 w-full sm:w-auto">
              <Search className="mr-1.5 h-4 w-4" /> Theo dõi đơn hàng
            </Button>
          </Link>
        ) : (
          <Link to={`/orders/${data.id}`}>
            <Button variant="outline" className="h-11 rounded-xl px-6 w-full sm:w-auto">
              Xem chi tiết đơn hàng <ArrowRight className="ml-1.5 h-4 w-4" />
            </Button>
          </Link>
        )}
        <Link to="/books">
          <Button className="h-11 rounded-xl px-6 w-full sm:w-auto">
            Tiếp tục mua sắm <ArrowRight className="ml-1.5 h-4 w-4" />
          </Button>
        </Link>
      </div>
    </div>
  )
}