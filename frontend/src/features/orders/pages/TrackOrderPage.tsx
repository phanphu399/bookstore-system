import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { useMutation } from '@tanstack/react-query'
import { PackageSearch, QrCode } from 'lucide-react'
import { ordersApi } from '@/api/orders.ts'
import { errorMessage } from '@/api/client.ts'
import { formatCurrency, formatDateTime } from '@/lib/format.ts'
import { Alert } from '@/features/shared/ui/Alert.tsx'
import { Button } from '@/features/shared/ui/Button.tsx'
import { CopyButton } from '@/features/shared/ui/CopyButton.tsx'
import { Field } from '@/features/shared/ui/Field.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { PageHeader } from '@/features/shared/ui/PageHeader.tsx'
import { StatusBadge } from '@/features/shared/ui/StatusBadge.tsx'
import { ImageWithFallback } from '@/features/shared/ui/ImageWithFallback.tsx'
import { SacombankPaymentCard } from '@/features/orders/components/SacombankPaymentCard.tsx'
import type { OrderResponse } from '@/types/commerce.ts'

/**
 * Tra cứu đơn hàng cho khách vãng lai: chỉ cần nhập mã đơn hàng.
 *
 * <p>Mã đơn sinh theo quy cách "ORD" + timestamp base36 + chuỗi ngẫu nhiên và được
 * kiểm tra trùng lúc tạo — đủ độ khó để dùng làm thông tin tra cứu công khai.
 */
export function TrackOrderPage() {
  const [searchParams] = useSearchParams()
  // Nhận sẵn mã đơn từ URL (?orderNumber=...) — link trong email/trang đặt hàng
  // thành công của khách vãng lai tự tra cứu luôn, không phải gõ lại.
  const [orderNumber, setOrderNumber] = useState(() =>
    (searchParams.get('orderNumber') ?? '').toUpperCase(),
  )

  const lookup = useMutation({
    mutationFn: (code: string) => ordersApi.track(code),
  })

  const autoLookupDone = useRef(false)
  useEffect(() => {
    if (autoLookupDone.current) return
    const code = searchParams.get('orderNumber')?.trim()
    if (!code) return
    autoLookupDone.current = true
    lookup.mutate(code.toUpperCase())
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [searchParams])

  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    const code = orderNumber.trim()
    if (!code) return
    lookup.mutate(code)
  }

  const order: OrderResponse | undefined = lookup.data

  return (
    <div className="mx-auto max-w-3xl space-y-6 py-6">
      <PageHeader
        title="Tra cứu đơn hàng"
        description="Nhập mã đơn hàng in trên phiếu xác nhận để xem trạng thái đơn (dành cho khách mua không cần tài khoản)."
      />

      <form onSubmit={onSubmit} className="rounded-2xl border bg-card p-5 shadow-2xs space-y-4">
        <Field label="Mã đơn hàng" required>
          <Input
            value={orderNumber}
            onChange={(e) => setOrderNumber(e.target.value.toUpperCase())}
            placeholder="Ví dụ: ORD1Z4K9XABC12"
            className="rounded-xl h-10 font-mono uppercase"
            maxLength={20}
          />
        </Field>
        <Button
          type="submit"
          loading={lookup.isPending}
          disabled={!orderNumber.trim()}
          className="h-11 rounded-xl px-6 font-semibold"
        >
          <PackageSearch className="mr-2 h-4 w-4" /> Tra cứu
        </Button>
      </form>

      {lookup.isError && (
        <Alert variant="destructive" title="Không tìm thấy đơn hàng">
          {errorMessage(lookup.error)}
        </Alert>
      )}

      {order && (
        <div className="space-y-6">
          <div className="rounded-2xl border bg-card p-5 shadow-2xs flex flex-wrap items-center justify-between gap-3">
            <div>
              <p className="text-[10px] font-bold uppercase tracking-wider text-muted-foreground">
                Mã đơn hàng
              </p>
              <div className="flex items-center gap-1.5">
                <p className="font-mono text-lg font-bold text-foreground">{order.orderNumber}</p>
                <CopyButton value={order.orderNumber} label="Sao chép mã đơn hàng" />
              </div>
            </div>
            <StatusBadge status={order.status} type="order" />
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <div className="rounded-2xl border bg-card p-5 shadow-2xs space-y-2 text-sm">
              <h3 className="font-bold text-foreground">Thông tin giao hàng</h3>
              <p className="text-muted-foreground">
                <span className="font-semibold text-foreground">{order.shippingName}</span> — {order.shippingPhone}
              </p>
              <p className="text-muted-foreground">{order.shippingAddress}</p>
            </div>
            <div className="rounded-2xl border bg-card p-5 shadow-2xs space-y-2 text-sm">
              <h3 className="font-bold text-foreground">Thời gian & thanh toán</h3>
              <p className="text-muted-foreground">Đặt lúc: {formatDateTime(order.createdAt)}</p>
              <p className="text-muted-foreground">
                Phương thức:{' '}
                {order.paymentMethod === 'BANK_TRANSFER' ? (
                  <span className="inline-flex items-center gap-1 font-semibold text-blue-600 dark:text-blue-400">
                    <QrCode className="h-3.5 w-3.5" /> Chuyển khoản VietQR Sacombank
                  </span>
                ) : (
                  <span className="font-semibold text-emerald-600 dark:text-emerald-400">
                    Tiền mặt khi nhận hàng (COD)
                  </span>
                )}
              </p>
            </div>
          </div>

          {order.paymentMethod === 'BANK_TRANSFER' && order.status !== 'CANCELLED' && (
            <SacombankPaymentCard
              amount={order.totalAmount}
              orderNumber={order.orderNumber}
              layout="horizontal"
            />
          )}

          <div className="rounded-2xl border bg-card p-5 shadow-2xs space-y-3">
            <h3 className="font-bold text-foreground">Chi tiết đơn hàng</h3>
            {order.items.map((item, index) => (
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
                {formatCurrency(order.totalAmount)}
              </span>
            </div>
          </div>

          <div className="text-center">
            <Link to="/books" className="text-sm font-semibold text-primary hover:underline">
              Tiếp tục mua sắm
            </Link>
          </div>
        </div>
      )}
    </div>
  )
}