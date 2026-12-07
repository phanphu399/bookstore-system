import { useEffect, useMemo, useRef, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  Banknote,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Clock,
  Lock,
  MapPin,
  QrCode,
  ShieldCheck,
  Sparkles,
  Truck,
} from 'lucide-react'
import { booksApi } from '@/api/books.ts'
import { ordersApi } from '@/api/orders.ts'
import { shippingApi } from '@/api/shipping.ts'
import { addressesApi } from '@/api/addresses.ts'
import { errorMessage } from '@/api/client.ts'
import { fieldErrorsFrom } from '@/lib/api-error.ts'
import { env } from '@/lib/env.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { guestCartStore } from '@/features/cart/guest-cart.ts'
import { useCartView } from '@/features/cart/hooks/useCartView.ts'
import { formatCurrency } from '@/lib/format.ts'
import { collectFieldErrors, checkoutSchema, type FieldErrors } from '@/lib/validation.ts'
import { useAuth } from '@/app/hooks/useAuth.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { AddressListModal } from '@/features/address/components/AddressListModal.tsx'
import { AddressMapModal } from '@/features/address/components/AddressMapModal.tsx'
import { AddressAutocompleteInput } from '@/features/address/components/AddressAutocompleteInput.tsx'
import { CheckoutVoucherPanel } from '@/features/orders/components/CheckoutVoucherPanel.tsx'
import { TurnstileWidget } from '@/features/orders/components/TurnstileWidget.tsx'
import type { UserAddress } from '@/types/address.ts'
import { Alert } from '@/features/shared/ui/Alert.tsx'
import { Button } from '@/features/shared/ui/Button.tsx'
import { EmptyState } from '@/features/shared/ui/EmptyState.tsx'
import { Field } from '@/features/shared/ui/Field.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { PageHeader } from '@/features/shared/ui/PageHeader.tsx'
import { PageSpinner } from '@/features/shared/ui/Spinner.tsx'
import { Textarea } from '@/features/shared/ui/Textarea.tsx'
import { ImageWithFallback } from '@/features/shared/ui/ImageWithFallback.tsx'
import { cn } from '@/lib/utils.ts'
import type { LucideIcon } from 'lucide-react'
import type { PaymentMethod, OrderResponse } from '@/types/commerce.ts'
import type { VoucherValidationResponse } from '@/types/voucher.ts'
import { SacombankPaymentCard } from '@/features/orders/components/SacombankPaymentCard.tsx'

/** Modal giả lập thanh toán QR — đếm ngược 15s, hiện tick xanh rồi chuyển trang thành công */
function QrPaymentModal({
  order,
  finalAmount,
  onDone,
}: {
  order: OrderResponse
  finalAmount: number
  onDone: () => void
}) {
  const COUNTDOWN = 15
  const SUCCESS_DELAY_MS = 900
  const [seconds, setSeconds] = useState(COUNTDOWN)
  const [isSuccess, setIsSuccess] = useState(false)
  // Giữ callback mới nhất mà không đưa onDone vào dependency: component cha tạo
  // arrow function mới mỗi lần render, làm timer bị reset liên tục.
  const onDoneRef = useRef(onDone)
  onDoneRef.current = onDone

  useEffect(() => {
    if (seconds <= 0) {
      setIsSuccess(true)
      const t = setTimeout(() => onDoneRef.current(), SUCCESS_DELAY_MS)
      return () => clearTimeout(t)
    }
    const t = setTimeout(() => setSeconds((s) => s - 1), 1000)
    return () => clearTimeout(t)
  }, [seconds])

  const pct = ((COUNTDOWN - seconds) / COUNTDOWN) * 100

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 backdrop-blur-sm p-4">
      <div className="relative w-full max-w-lg rounded-2xl border bg-card shadow-2xl overflow-hidden animate-in fade-in zoom-in-95 duration-200">
        {/* Progress bar chạy trên đầu */}
        <div
          className="absolute top-0 left-0 h-1 bg-emerald-500 transition-all duration-1000 ease-linear"
          style={{ width: `${pct}%` }}
        />
        <div className="p-5 sm:p-6 space-y-4">
          {/* Header */}
          <div className="flex items-center gap-3">
            <div
              className={cn(
                'flex h-10 w-10 items-center justify-center rounded-xl text-white shrink-0',
                isSuccess ? 'bg-emerald-600' : 'bg-blue-600',
              )}
            >
              {isSuccess ? (
                <CheckCircle2 className="h-5 w-5" aria-hidden="true" />
              ) : (
                <QrCode className="h-5 w-5" aria-hidden="true" />
              )}
            </div>
            <div>
              <h2 className="font-bold text-base text-foreground">
                {isSuccess ? 'Thanh toán thành công' : 'Quét mã QR để thanh toán'}
              </h2>
              <p className="text-xs text-muted-foreground">
                Mã đơn: <span className="font-mono font-bold text-foreground">{order.orderNumber}</span>
              </p>
            </div>
          </div>

          {isSuccess ? (
            <div
              className="flex flex-col items-center justify-center gap-3 py-8 animate-in fade-in duration-200"
              role="status"
              aria-live="polite"
            >
              <div className="relative flex h-20 w-20 items-center justify-center">
                <span
                  className="payment-success-ring absolute inset-0 rounded-full bg-emerald-500/25"
                  aria-hidden="true"
                />
                <span
                  className="payment-success-pop flex h-16 w-16 items-center justify-center rounded-full bg-emerald-500 text-white shadow-lg"
                  aria-hidden="true"
                >
                  <CheckCircle2 className="h-9 w-9" />
                </span>
              </div>
              <p className="text-base font-bold text-emerald-700 dark:text-emerald-400">Đã thanh toán</p>
              <p className="text-xs text-muted-foreground">Đang chuyển đến trang chi tiết đơn hàng…</p>
            </div>
          ) : (
            <>
              {/* QR Card */}
              <SacombankPaymentCard
                amount={finalAmount}
                orderNumber={order.orderNumber}
                layout="horizontal"
                hideHeader
              />

              {/* Countdown */}
              <div className="rounded-xl border border-emerald-500/30 bg-emerald-500/5 p-3 flex items-center gap-3">
                <Clock className="h-5 w-5 text-emerald-600 shrink-0 animate-pulse" />
                <div className="flex-1 min-w-0">
                  <p className="text-sm font-semibold text-emerald-700 dark:text-emerald-400">
                    Đang xử lý thanh toán…
                  </p>
                  <p className="text-xs text-muted-foreground">
                    Hệ thống sẽ xác nhận tự động sau{' '}
                    <span className="font-bold text-emerald-600 tabular-nums">{seconds}s</span>
                  </p>
                </div>
                {/* Vòng tròn đếm ngược */}
                <svg className="h-10 w-10 shrink-0 -rotate-90" viewBox="0 0 36 36">
                  <circle
                    cx="18" cy="18" r="15.9" fill="none"
                    stroke="currentColor" strokeWidth="2"
                    className="text-muted/30"
                  />
                  <circle
                    cx="18" cy="18" r="15.9" fill="none"
                    stroke="currentColor" strokeWidth="2.5"
                    strokeLinecap="round"
                    className="text-emerald-500 transition-all duration-1000 ease-linear"
                    style={{
                      strokeDasharray: `${pct} 100`,
                    }}
                  />
                </svg>
                <span className="text-sm font-bold tabular-nums text-foreground w-6 text-center">{seconds}</span>
              </div>
            </>
          )}
        </div>
      </div>
    </div>
  )
}


interface CheckoutForm {
  shippingName: string
  shippingPhone: string
  shippingAddress: string
  /** Chỉ dùng cho khách vãng lai (tuỳ chọn) — nhận thư xác nhận đơn qua email. */
  email: string
  note: string
}

const STEPS: { key: 'info' | 'payment' | 'review'; title: string; short: string; icon: LucideIcon }[] = [
  { key: 'info', title: 'Thông tin nhận hàng', short: 'Thông tin', icon: Truck },
  { key: 'payment', title: 'Phương thức thanh toán', short: 'Thanh toán', icon: QrCode },
  { key: 'review', title: 'Xác nhận & Đặt hàng', short: 'Xác nhận', icon: Lock },
]

const IDEMPOTENCY_KEY_STORAGE_PREFIX = 'checkout:idempotency-key:'

/** Sinh khoá chống trùng cho một phiên đặt hàng. */
function generateIdempotencyKey(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID()
  }
  return `key-${Date.now()}-${Math.random().toString(36).slice(2)}`
}

/** Giữ khoá theo từng phiên đặt hàng — reload hay retry vẫn trả lại đúng đơn đã tạo. */
function getOrCreateIdempotencyKey(scope: string): string {
  const storageKey = `${IDEMPOTENCY_KEY_STORAGE_PREFIX}${scope}`
  const existing = window.sessionStorage.getItem(storageKey)
  if (existing) return existing
  const key = generateIdempotencyKey()
  window.sessionStorage.setItem(storageKey, key)
  return key
}

/** Đặt hàng thành công: khoá đã tiêu thụ, phiên sau phải dùng khoá mới. */
function clearIdempotencyKey(scope: string): void {
  window.sessionStorage.removeItem(`${IDEMPOTENCY_KEY_STORAGE_PREFIX}${scope}`)
}

/**
 * Trang thanh toán đặt hàng (3 bước + stepper, docs 06 §9):
 * - Bước 1 Thông tin nhận hàng (validate trực quan)
 * - Bước 2 Phương thức thanh toán (VietQR Sacombank / COD)
 * - Bước 3 Xác nhận & đặt hàng → điều hướng sang trang CheckoutSuccess
 * - Hỗ trợ đặt hàng từ giỏ (cart) lẫn mua ngay (buy-now)
 * - Khách vãng lai: mua ngay 1 sách hoặc đặt từ giỏ localStorage (không cần tài khoản)
 */
export function CheckoutPage() {
  const [params] = useSearchParams()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const toast = useToast()
  const { user } = useAuth()

  const bookId = params.get('bookId')
  const quantity = Math.max(Number(params.get('quantity') ?? '1') || 1, 1)
  const isBuyNow = Boolean(bookId)
  /** Khách vãng lai: không tài khoản — giỏ để localStorage, đặt qua /orders/guest. */
  const isGuest = !user

  const [step, setStep] = useState(0)
  const [form, setForm] = useState<CheckoutForm>({
    shippingName: '',
    shippingPhone: '',
    shippingAddress: '',
    email: '',
    note: '',
  })
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>('BANK_TRANSFER')
  const [errors, setErrors] = useState<FieldErrors>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [appliedVoucher, setAppliedVoucher] = useState<VoucherValidationResponse | null>(null)

  // Modal QR giả lập thanh toán chuyển khoản
  const [qrOrder, setQrOrder] = useState<OrderResponse | null>(null)

  // Chống bot cho đơn khách vãng lai: honeypot + thời điểm mở form + khoá chống trùng + Turnstile.
  const [honeypot, setHoneypot] = useState('')
  const [turnstileToken, setTurnstileToken] = useState<string | null>(null)
  const formOpenedAtRef = useRef(Date.now())

  const [addressListModalOpen, setAddressListModalOpen] = useState(false)
  const [mapModalOpen, setMapModalOpen] = useState(false)
  const [selectedAddress, setSelectedAddress] = useState<UserAddress | null>(null)

  const { data: addresses = [] } = useQuery({
    queryKey: queryKeys.addresses,
    queryFn: addressesApi.list,
    enabled: Boolean(user),
  })

  // Chỉ render widget Turnstile khi server thực sự bật xác minh — tránh hiện widget mà
  // siteverify không bao giờ được gọi (Cloudflare cảnh báo) và tránh hiện thừa với khách đã đăng nhập.
  const { data: checkoutConfig } = useQuery({
    queryKey: queryKeys.checkoutConfig,
    queryFn: ordersApi.getCheckoutConfig,
    staleTime: 10 * 60_000,
    retry: false,
    enabled: isGuest,
  })

  useEffect(() => {
    if (addresses.length > 0) {
      if (!selectedAddress) {
        const def = addresses.find((a) => a.isDefault) || addresses[0]
        if (def) {
          setSelectedAddress(def)
          setForm((current) => ({
            ...current,
            shippingName: def.recipientName,
            shippingPhone: def.phone,
            shippingAddress: def.fullAddress || def.detailAddress,
          }))
        }
      }
    } else if (user) {
      setForm((current) => ({
        ...current,
        shippingName: current.shippingName || user.fullName,
        shippingPhone: current.shippingPhone || user.phone || '',
      }))
    }
  }, [addresses, user, selectedAddress])

  const handleSelectAddress = (addr: UserAddress) => {
    setSelectedAddress(addr)
    setForm((current) => ({
      ...current,
      shippingName: addr.recipientName,
      shippingPhone: addr.phone,
      shippingAddress: addr.fullAddress || addr.detailAddress,
    }))
  }

  // Giỏ server (đã đăng nhập) hoặc giỏ localStorage (khách) — chỉ cần khi không mua ngay
  const cart = useCartView({ enabled: !isBuyNow })

  // Mỗi ý định mua (cuốn cụ thể hoặc nội dung giỏ) có một khoá riêng, tồn tại qua reload.
  const idempotencyScope = isBuyNow
    ? `book:${bookId ?? ''}:${quantity}`
    : (cart.data?.items ?? []).map((item) => `${item.bookId}:${item.quantity}`).join('|') || 'cart'
  const idempotencyKey = useMemo(
    () => getOrCreateIdempotencyKey(idempotencyScope),
    [idempotencyScope],
  )

  const book = useQuery({
    queryKey: queryKeys.book(bookId ?? ''),
    queryFn: () => booksApi.detail(bookId as string),
    enabled: isBuyNow,
  })

  // Phí ship dự kiến: server tính lại lúc đặt hàng, nhưng checkout cần hiện đúng tổng tạm tính
  // và truyền cùng số đó để mã miễn phí ship được đánh giá đúng.
  const shippingSettings = useQuery({
    queryKey: queryKeys.shippingSettings,
    queryFn: shippingApi.getSettings,
  })

  const mutation = useMutation({
    mutationFn: (payload: CheckoutForm) => {
      if (isGuest) {
        const items = isBuyNow
          ? [{ bookId: bookId as string, quantity }]
          : (cart.data?.items ?? []).map((item) => ({
              bookId: item.bookId,
              quantity: item.quantity,
            }))
        return ordersApi.guestCheckout({
          shippingName: payload.shippingName,
          shippingPhone: payload.shippingPhone,
          shippingAddress: payload.shippingAddress,
          email: payload.email || undefined,
          paymentMethod,
          note: payload.note || undefined,
          voucherCode: appliedVoucher?.code ?? undefined,
          items,
          idempotencyKey,
          website: honeypot || undefined,
          formOpenedAt: formOpenedAtRef.current,
          turnstileToken: turnstileToken ?? undefined,
        })
      }
      return isBuyNow
        ? ordersApi.buyNow({
            bookId: bookId as string,
            quantity,
            shippingName: payload.shippingName,
            shippingPhone: payload.shippingPhone,
            shippingAddress: payload.shippingAddress,
            paymentMethod,
            note: payload.note || undefined,
            voucherCode: appliedVoucher?.code ?? undefined,
            idempotencyKey,
          })
        : ordersApi.checkout({
            shippingName: payload.shippingName,
            shippingPhone: payload.shippingPhone,
            shippingAddress: payload.shippingAddress,
            paymentMethod,
            note: payload.note || undefined,
            voucherCode: appliedVoucher?.code ?? undefined,
            idempotencyKey,
          })
    },
    onSuccess: (order) => {
      toast.success('Đặt hàng thành công!', `Mã đơn hàng: ${order.orderNumber}`)
      clearIdempotencyKey(idempotencyScope)
      // Đặt từ giỏ (khách hoặc đã đăng nhập): dọn nguồn giỏ tương ứng
      if (!isBuyNow) {
        if (isGuest) guestCartStore.clear()
        else void queryClient.invalidateQueries({ queryKey: queryKeys.cart })
      }
      // Mã đã tiêu thụ nên badge ví và danh sách gợi ý ở checkout phải tính lại.
      if (appliedVoucher) {
        void queryClient.invalidateQueries({ queryKey: queryKeys.myVoucherCount })
        void queryClient.invalidateQueries({ queryKey: queryKeys.myVoucherWallet })
        void queryClient.invalidateQueries({ queryKey: ['vouchers', 'my', 'usable'] })
      }
      // Nếu chọn chuyển khoản: hiện modal QR trước, sau 15s mới chuyển trang
      if (order.paymentMethod === 'BANK_TRANSFER') {
        setQrOrder(order)
      } else {
        // Khách vãng lai không xem lại được đơn qua API "đơn của tôi" → truyền đơn qua state
        // để trang thành công hiển thị ngay, kèm hướng dẫn tra cứu nếu khách tải lại trang.
        navigate(`/checkout/success/${order.id}`, { replace: true, state: { order } })
      }
    },
    onError: (error) => {
      setErrors(fieldErrorsFrom(error))
      setFormError(errorMessage(error))
    },
  })

  /** Bước 1 → 2: validate thông tin nhận hàng. */
  const goToPayment = () => {
    setFormError(null)
    const validation = collectFieldErrors(checkoutSchema, form)
    if (!validation.success) {
      setErrors(validation.errors)
      return
    }
    setErrors({})
    setStep(1)
  }

  const submit = () => {
    setFormError(null)
    const validation = collectFieldErrors(checkoutSchema, form)
    if (!validation.success) {
      setErrors(validation.errors)
      setStep(0)
      return
    }
    mutation.mutate({ ...form })
  }

  if (isBuyNow && book.isLoading) return <PageSpinner label="Đang chuẩn bị thông tin sản phẩm…" />
  if (!isBuyNow && user && cart.isLoading) return <PageSpinner label="Đang kiểm tra giỏ hàng…" />

  const emptyCart = !isBuyNow && (!cart.data || cart.data.items.length === 0)

  // Khách không mua ngay mà giỏ localStorage trống: chỉ mua nhanh cần chọn sách trước
  if (isGuest && emptyCart) {
    return (
      <div className="space-y-6 max-w-xl mx-auto py-8">
        <PageHeader title="Thanh Toán" />
        <EmptyState
          title="Giỏ hàng của bạn đang trống"
          description="Hãy chọn vài cuốn sách vào giỏ — bạn có thể đặt hàng không cần tài khoản."
          action={<Button onClick={() => navigate('/books')}>Xem sách ngay</Button>}
        />
      </div>
    )
  }

  if (!isGuest && emptyCart) {
    return (
      <div className="space-y-6 max-w-xl mx-auto py-8">
        <PageHeader title="Thanh Toán" />
        <EmptyState
          title="Giỏ hàng đang trống"
          description="Bạn chưa có sản phẩm nào để thanh toán. Hãy chọn một vài cuốn sách trước nhé."
          action={<Button onClick={() => navigate('/books')}>Xem sách ngay</Button>}
        />
      </div>
    )
  }

  const subtotal = isBuyNow ? (book.data?.price ?? 0) * quantity : (cart.data?.totalAmount ?? 0)

  // Mirror `ShippingSettings.feeFor(subtotal)`: tắt / phí 0 / đạt ngưỡng đều ra 0đ.
  const shippingFee = (() => {
    const settings = shippingSettings.data
    if (!settings?.enabled || settings.flatFee <= 0) return 0
    const threshold = settings.freeShippingThreshold
    if (threshold != null && threshold > 0 && subtotal >= threshold) return 0
    return settings.flatFee
  })()

  const freeShippingGap = (() => {
    const settings = shippingSettings.data
    if (!settings?.enabled || !settings.freeShippingEnabled || !settings.freeShippingThreshold) return null
    const missing = settings.freeShippingThreshold - subtotal
    return missing > 0 ? missing : null
  })()

  const checkoutItems = isBuyNow
    ? bookId
      ? [{ bookId, quantity }]
      : []
    : (cart.data?.items ?? []).map((item) => ({
        bookId: item.bookId,
        quantity: item.quantity,
      }))

  const discountAmount = Math.min(appliedVoucher?.discountAmount ?? 0, subtotal + shippingFee)
  const finalAmount = Math.max(subtotal + shippingFee - discountAmount, 0)

  return (
    <div className="space-y-8 max-w-5xl mx-auto">
      <div className="flex flex-col gap-3 border-b pb-4 sm:flex-row sm:items-center sm:justify-between">
        <div className="min-w-0">
          <PageHeader
            title="Thanh Toán Đơn Hàng"
            description="Hoàn tất thông tin giao hàng và chọn cách thanh toán phù hợp."
          />
        </div>
        <Link
          to={isGuest && isBuyNow ? '/books' : '/cart'}
          className="inline-flex shrink-0 items-center gap-1 text-xs font-semibold text-muted-foreground hover:text-foreground"
        >
          <ChevronLeft className="h-3.5 w-3.5" />{' '}
          {isGuest && isBuyNow ? 'Tiếp tục xem sách' : 'Quay lại giỏ hàng'}
        </Link>
      </div>

      {/* Stepper 3 bước */}
      <nav aria-label="Tiến trình thanh toán" className="flex items-center gap-2 sm:gap-0">
        {STEPS.map((s, index) => {
          const Icon = s.icon
          const isDone = index < step
          const isCurrent = index === step
          return (
            <div key={s.key} className="flex flex-1 items-center gap-2 sm:gap-3 last:flex-none">
              <button
                type="button"
                disabled={!isDone}
                onClick={() => isDone && setStep(index)}
                className={cn(
                  'flex items-center gap-2 sm:gap-2.5 rounded-full py-1 pr-2 sm:pr-3 transition-colors',
                  isCurrent || isDone ? '' : 'cursor-default',
                )}
              >
                <span
                  className={cn(
                    'flex h-8 w-8 items-center justify-center rounded-full border-2 text-xs font-bold transition-colors sm:h-9 sm:w-9',
                    isDone
                      ? 'border-primary bg-primary text-primary-foreground'
                      : isCurrent
                        ? 'border-primary bg-primary/10 text-primary'
                        : 'border-border bg-muted/50 text-muted-foreground',
                  )}
                >
                  {isDone ? <CheckCircle2 className="h-4 w-4 sm:h-4.5 sm:w-4.5" /> : <Icon className="h-4 w-4 sm:h-4.5 sm:w-4.5" />}
                </span>
                <span
                  className={cn(
                    'text-xs font-semibold sm:text-sm transition-colors',
                    isCurrent ? 'text-foreground' : isDone ? 'text-primary' : 'text-muted-foreground',
                    'hidden sm:block',
                  )}
                >
                  {s.short}
                </span>
              </button>

              {index < STEPS.length - 1 && (
                <div className="relative mx-1 h-px flex-1 bg-border sm:mx-2">
                  <div
                    className={cn(
                      'absolute inset-y-0 left-0 bg-primary transition-all duration-500',
                      isDone ? 'w-full' : 'w-0',
                    )}
                  />
                </div>
              )}
            </div>
          )
        })}
      </nav>

      <div className="grid gap-8 lg:grid-cols-[1fr_380px] items-start">
        <div className="space-y-6">
          {formError && (
            <Alert variant="destructive" title="Không thể hoàn tất đặt hàng">
              {formError}
            </Alert>
          )}

          {/* Bước 1: Thông tin nhận hàng */}
          {step === 0 && (
            <div className="rounded-2xl border bg-card p-4 space-y-4 shadow-2xs sm:p-6">
              <div className="flex items-center justify-between border-b pb-3">
                <h3 className="font-bold text-base text-foreground flex items-center gap-2">
                  <Truck className="h-5 w-5 text-primary" /> Thông tin nhận hàng
                </h3>

                {addresses.length > 0 && (
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    onClick={() => setAddressListModalOpen(true)}
                    className="rounded-xl h-8 px-3 text-xs font-semibold"
                  >
                    Sổ địa chỉ ({addresses.length})
                  </Button>
                )}
              </div>

              {/* Shopee-style Active Address Banner if an address is selected */}
              {selectedAddress && (
                <div className="relative overflow-hidden rounded-xl border border-red-500/20 bg-gradient-to-r from-red-500/[0.04] via-card to-card p-4 space-y-2">
                  <div className="absolute top-0 left-0 right-0 h-1 bg-gradient-to-r from-red-500 via-orange-400 to-amber-500" />
                  <div className="flex items-start justify-between gap-2">
                    <div className="flex items-center gap-2 text-xs font-bold text-red-600 dark:text-red-400 uppercase tracking-wider">
                      <MapPin className="h-3.5 w-3.5" />
                      <span>Địa chỉ nhận hàng đã chọn</span>
                    </div>
                    <div className="flex items-center gap-2">
                      {selectedAddress.isDefault && (
                        <span className="rounded-md bg-emerald-500/10 px-2 py-0.5 text-[10px] font-semibold text-emerald-600 dark:text-emerald-400 border border-emerald-500/20">
                          Mặc định
                        </span>
                      )}
                      <button
                        type="button"
                        onClick={() => setAddressListModalOpen(true)}
                        className="text-xs text-primary font-semibold hover:underline cursor-pointer"
                      >
                        Thay đổi
                      </button>
                    </div>
                  </div>
                  <div className="flex flex-wrap items-center gap-2 text-sm font-bold text-foreground">
                    <span>{selectedAddress.recipientName}</span>
                    <span className="text-muted-foreground font-normal">({selectedAddress.phone})</span>
                  </div>
                  <p className="text-xs sm:text-sm text-foreground/90 font-medium">
                    {selectedAddress.fullAddress || selectedAddress.detailAddress}
                  </p>
                </div>
              )}

              <div className="grid gap-4 sm:grid-cols-2">
                <Field label="Họ và tên người nhận" error={errors.shippingName} required>
                  <Input
                    value={form.shippingName}
                    onChange={(e) => setForm({ ...form, shippingName: e.target.value })}
                    placeholder="Ví dụ: Nguyễn Văn A"
                    className="rounded-xl h-10"
                  />
                </Field>

                <Field label="Số điện thoại liên hệ" error={errors.shippingPhone} required>
                  <Input
                    value={form.shippingPhone}
                    onChange={(e) => setForm({ ...form, shippingPhone: e.target.value })}
                    placeholder="Ví dụ: 0912345678"
                    className="rounded-xl h-10"
                  />
                </Field>
              </div>

              {isGuest && (
                <Field label="Email nhận xác nhận đơn (tuỳ chọn)" error={errors.email}>
                  <Input
                    type="email"
                    value={form.email}
                    onChange={(e) => setForm({ ...form, email: e.target.value })}
                    placeholder="Ví dụ: ban@email.com"
                    className="rounded-xl h-10"
                  />
                </Field>
              )}

              <div className="space-y-1">
                <label className="text-xs sm:text-sm font-semibold text-foreground">
                  Địa chỉ giao hàng chi tiết <span className="text-destructive">*</span>
                </label>
                <AddressAutocompleteInput
                  value={form.shippingAddress}
                  onChange={(val) => setForm({ ...form, shippingAddress: val })}
                  onSelectSuggestion={(s) => {
                    setForm({ ...form, shippingAddress: s.displayName })
                  }}
                  onOpenMap={() => setMapModalOpen(true)}
                  error={errors.shippingAddress}
                  placeholder="Gõ số nhà, tên đường, trường học, toà nhà (ví dụ: Đại học Cần Thơ, 3/2…)"
                />
              </div>

              <Field label="Ghi chú đơn hàng (tuỳ chọn)" error={errors.note}>
                <Textarea
                  value={form.note}
                  onChange={(e) => setForm({ ...form, note: e.target.value })}
                  placeholder="Ví dụ: Giao giờ hành chính, gọi trước khi giao…"
                  rows={3}
                  className="rounded-xl"
                />
              </Field>

              {/* Honeypot chống bot: ẩn với người dùng, bot thường tự điền vào đây. */}
              <input
                type="text"
                name="website"
                tabIndex={-1}
                autoComplete="off"
                aria-hidden="true"
                value={honeypot}
                onChange={(e) => setHoneypot(e.target.value)}
                className="hidden"
              />

              <div className="flex justify-end pt-2">
                <Button type="button" size="lg" onClick={goToPayment} className="h-11 rounded-xl font-semibold px-6">
                  Tiếp tục thanh toán <ChevronRight className="ml-1.5 h-4 w-4" />
                </Button>
              </div>
            </div>
          )}

          {/* Bước 2: Phương thức thanh toán */}
          {step === 1 && (
            <div className="rounded-2xl border bg-card p-4 space-y-4 shadow-2xs sm:p-6">
              <h3 className="font-bold text-base text-foreground flex items-center gap-2 border-b pb-3">
                <ShieldCheck className="h-5 w-5 text-emerald-600" /> Phương thức thanh toán
              </h3>

              <div className="space-y-3">
                {/* Option 1: VietQR Sacombank */}
                <div
                  onClick={() => setPaymentMethod('BANK_TRANSFER')}
                  className={`cursor-pointer rounded-xl border p-4 transition-all ${
                    paymentMethod === 'BANK_TRANSFER'
                      ? 'border-blue-500 bg-blue-50/50 dark:bg-blue-950/30 ring-2 ring-blue-500/20'
                      : 'border-border/70 hover:bg-muted/40'
                  }`}
                >
                  <div className="flex items-start justify-between gap-3">
                    <div className="flex min-w-0 items-start gap-3">
                      <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-blue-600 text-white shadow-2xs">
                        <QrCode className="h-5 w-5" />
                      </div>
                      <div className="min-w-0">
                        <p className="text-sm font-bold text-foreground">
                          Chuyển khoản VietQR Sacombank (PHAN MY PHU)
                        </p>
                        <p className="text-xs text-muted-foreground mt-0.5">
                          Quét mã QR để thanh toán nhanh chóng và an toàn
                        </p>
                      </div>
                    </div>
                    <div
                      className={`h-5 w-5 shrink-0 rounded-full border flex items-center justify-center ${
                        paymentMethod === 'BANK_TRANSFER'
                          ? 'border-blue-600 bg-blue-600 text-white'
                          : 'border-muted-foreground/40'
                      }`}
                    >
                      {paymentMethod === 'BANK_TRANSFER' && <CheckCircle2 className="h-4 w-4" />}
                    </div>
                  </div>

                  {paymentMethod === 'BANK_TRANSFER' && (
                    <div className="mt-3.5 pt-3 border-t border-border/60 text-xs text-muted-foreground space-y-1.5 animate-in fade-in duration-200">
                      <div className="flex items-center gap-2 font-semibold text-primary">
                        <Sparkles className="h-3.5 w-3.5" />
                        <span>Mã đơn hàng và mã VietQR thanh toán sẽ được tạo ngay sau khi bấm &ldquo;Xác nhận đặt hàng&rdquo;</span>
                      </div>
                      <p className="text-[11px] text-muted-foreground leading-relaxed pl-5.5">
                        Tài khoản thụ hưởng: <strong className="text-foreground">PHAN MY PHU</strong> — STK: <strong className="text-foreground font-mono">070136262120</strong> (Sacombank). Nội dung chuyển khoản sẽ tự động gán Mã đơn hàng để đối soát tự động.
                      </p>
                    </div>
                  )}
                </div>

                {/* Option 2: COD */}
                <div
                  onClick={() => setPaymentMethod('COD')}
                  className={`cursor-pointer rounded-xl border p-4 transition-all ${
                    paymentMethod === 'COD'
                      ? 'border-primary bg-primary/5 ring-2 ring-primary/20'
                      : 'border-border/70 hover:bg-muted/40'
                  }`}
                >
                  <div className="flex items-start justify-between gap-3">
                    <div className="flex items-start gap-3 min-w-0">
                      <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-emerald-600 text-white shadow-2xs">
                        <Banknote className="h-5 w-5" />
                      </div>
                      <div className="min-w-0">
                        <p className="text-sm font-semibold text-foreground">Thanh toán khi nhận hàng (COD)</p>
                        <p className="text-xs text-muted-foreground mt-0.5">
                          Kiểm tra sách khi shipper giao tới nơi rồi thanh toán tiền mặt
                        </p>
                      </div>
                    </div>
                    <div
                      className={`h-5 w-5 shrink-0 rounded-full border flex items-center justify-center ${
                        paymentMethod === 'COD'
                          ? 'border-primary bg-primary text-white'
                          : 'border-muted-foreground/40'
                      }`}
                    >
                      {paymentMethod === 'COD' && <CheckCircle2 className="h-4 w-4" />}
                    </div>
                  </div>
                </div>
              </div>

              <p className="text-[11px] text-muted-foreground leading-relaxed">
                Bạn sẽ nhận email xác nhận ngay sau khi đặt hàng. Vui lòng giữ nguyên nội dung chuyển
                khoản là mã đơn hàng để chúng tôi đối soát nhanh chóng.
              </p>

              {/* Nút hành động xuống hàng trên điện thoại — hàng ngang bị tràn ở 360px vì
                  Button có whitespace-nowrap. */}
              <div className="flex flex-col-reverse gap-2 pt-2 sm:flex-row sm:items-center sm:justify-between">
                <Button
                  type="button"
                  variant="outline"
                  onClick={() => setStep(0)}
                  className="h-11 w-full rounded-xl px-5 sm:w-auto"
                >
                  <ChevronLeft className="mr-1.5 h-4 w-4" /> Quay lại
                </Button>
                <Button
                  type="button"
                  size="lg"
                  onClick={() => setStep(2)}
                  className="h-11 w-full rounded-xl px-6 font-semibold whitespace-normal sm:w-auto sm:whitespace-nowrap"
                >
                  Xem & xác nhận <ChevronRight className="ml-1.5 h-4 w-4" />
                </Button>
              </div>
            </div>
          )}

          {/* Bước 3: Xác nhận & đặt hàng */}
          {step === 2 && (
            <div className="rounded-2xl border bg-card p-4 space-y-5 shadow-2xs sm:p-6">
              <h3 className="font-bold text-base text-foreground flex items-center gap-2 border-b pb-3">
                <CheckCircle2 className="h-5 w-5 text-emerald-600" /> Kiểm tra lại thông tin
              </h3>

              <div className="rounded-xl border border-border/70 p-4 space-y-2 text-sm">
                <div className="flex items-start gap-2.5">
                  <Truck className="mt-0.5 h-4 w-4 shrink-0 text-primary" />
                  <div>
                    <p className="font-semibold text-foreground">{form.shippingName} — {form.shippingPhone}</p>
                    <p className="text-muted-foreground">{form.shippingAddress}</p>
                    {form.email && <p className="text-muted-foreground">Email xác nhận: {form.email}</p>}
                    {form.note && <p className="mt-1 text-xs text-muted-foreground italic">"{form.note}"</p>}
                  </div>
                </div>
              </div>

              <div className="rounded-xl border border-border/70 p-4 flex items-center gap-3 text-sm">
                <span className="flex h-9 w-9 items-center justify-center rounded-lg bg-blue-600 text-white">
                  {paymentMethod === 'BANK_TRANSFER' ? <QrCode className="h-4 w-4" /> : <Banknote className="h-4 w-4" />}
                </span>
                <div>
                  <p className="font-semibold text-foreground">
                    {paymentMethod === 'BANK_TRANSFER' ? 'Chuyển khoản VietQR Sacombank' : 'Thanh toán COD'}
                  </p>
                  <p className="text-xs text-muted-foreground">
                    {paymentMethod === 'BANK_TRANSFER'
                      ? 'Chuyển khoản qua mã QR sau khi đặt hàng'
                      : 'Thanh toán tiền mặt khi shipper giao tới nơi'}
                  </p>
                </div>
              </div>

              <div className="space-y-3 max-h-64 overflow-y-auto pr-1">
                {isBuyNow && book.data && (
                  <div className="flex items-center gap-3 text-xs">
                    <div className="h-16 w-12 shrink-0 overflow-hidden rounded border bg-muted">
                      <ImageWithFallback src={book.data.imageUrl} alt={book.data.title} className="h-full w-full object-cover" />
                    </div>
                    <div className="flex-1 min-w-0">
                      <p className="font-semibold line-clamp-1 text-foreground">{book.data.title}</p>
                      <p className="text-muted-foreground mt-0.5">Số lượng: {quantity}</p>
                      <p className="font-bold text-primary">{formatCurrency(book.data.price * quantity)}</p>
                    </div>
                  </div>
                )}

                {!isBuyNow &&
                  cart.data?.items.map((item) => (
                    <div key={item.cartItemId} className="flex items-center gap-3 text-xs border-b pb-2.5 last:border-0">
                      <div className="h-14 w-10 shrink-0 overflow-hidden rounded border bg-muted">
                        <ImageWithFallback src={item.imageUrl} alt={item.title} className="h-full w-full object-cover" />
                      </div>
                      <div className="flex-1 min-w-0">
                        <p className="font-semibold line-clamp-1 text-foreground">{item.title}</p>
                        <p className="text-muted-foreground">x{item.quantity}</p>
                        <p className="font-bold text-primary">{formatCurrency(item.subtotal)}</p>
                      </div>
                    </div>
                  ))}
              </div>

              {isGuest && checkoutConfig?.turnstileEnabled && (
                <TurnstileWidget siteKey={env.turnstileSiteKey} onToken={setTurnstileToken} />
              )}

              <div className="flex flex-col-reverse gap-2 pt-1 sm:flex-row sm:items-center sm:justify-between">
                <Button
                  type="button"
                  variant="outline"
                  onClick={() => setStep(1)}
                  disabled={mutation.isPending}
                  className="h-12 w-full rounded-xl px-5 sm:w-auto"
                >
                  <ChevronLeft className="mr-1.5 h-4 w-4" /> Quay lại
                </Button>
                <Button
                  type="button"
                  size="lg"
                  loading={mutation.isPending}
                  onClick={submit}
                  className="h-12 w-full rounded-xl px-6 font-bold text-base shadow-sm whitespace-normal sm:w-auto sm:whitespace-nowrap"
                >
                  <Lock className="mr-2 h-4 w-4" /> Xác nhận đặt hàng
                </Button>
              </div>
            </div>
          )}
        </div>

        {/* Cột tóm tắt đơn hàng bên phải */}
        <div className="rounded-2xl border bg-card p-6 space-y-5 lg:sticky lg:top-24 shadow-sm">
          <h3 className="font-bold text-base text-foreground border-b pb-3">Đơn Hàng Của Bạn</h3>

          <div className="space-y-3 max-h-72 overflow-y-auto pr-1">
            {isBuyNow && book.data && (
              <div className="flex items-center gap-3 text-xs">
                <div className="h-16 w-12 shrink-0 overflow-hidden rounded border bg-muted">
                  <ImageWithFallback src={book.data.imageUrl} alt={book.data.title} className="h-full w-full object-cover" />
                </div>
                <div className="flex-1 min-w-0">
                  <p className="font-semibold line-clamp-1 text-foreground">{book.data.title}</p>
                  <p className="text-muted-foreground mt-0.5">Số lượng: {quantity}</p>
                  <p className="font-bold text-primary">{formatCurrency(book.data.price * quantity)}</p>
                </div>
              </div>
            )}

            {!isBuyNow &&
              cart.data?.items.map((item) => (
                <div key={item.cartItemId} className="flex items-center gap-3 text-xs border-b pb-2.5 last:border-0">
                  <div className="h-14 w-10 shrink-0 overflow-hidden rounded border bg-muted">
                    <ImageWithFallback src={item.imageUrl} alt={item.title} className="h-full w-full object-cover" />
                  </div>
                  <div className="flex-1 min-w-0">
                    <p className="font-semibold line-clamp-1 text-foreground">{item.title}</p>
                    <p className="text-muted-foreground">x{item.quantity}</p>
                    <p className="font-bold text-primary">{formatCurrency(item.subtotal)}</p>
                  </div>
                </div>
              ))}
          </div>

          <div className="border-t pt-3 space-y-2 text-xs">
            <div className="flex justify-between text-muted-foreground">
              <span>Tạm tính</span>
              <span className="font-medium text-foreground">{formatCurrency(subtotal)}</span>
            </div>
            <div className="flex justify-between text-muted-foreground">
              <span>Phí vận chuyển</span>
              <span
                className={cn(
                  'font-medium',
                  shippingFee > 0
                    ? 'text-foreground'
                    : 'text-emerald-600 dark:text-emerald-400',
                )}
              >
                {shippingFee > 0 ? formatCurrency(shippingFee) : 'Miễn phí'}
              </span>
            </div>
            {freeShippingGap != null && (
              <p className="text-[10px] leading-relaxed text-muted-foreground">
                Mua thêm {formatCurrency(freeShippingGap)} để được miễn phí vận chuyển.
              </p>
            )}
            {appliedVoucher && (
              <div className="flex justify-between text-emerald-600 dark:text-emerald-400">
                <span>Giảm giá ({appliedVoucher.code})</span>
                <span className="font-medium">−{formatCurrency(discountAmount)}</span>
              </div>
            )}
          </div>

          <div className="flex items-baseline justify-between">
            <span className="text-sm font-bold text-foreground">Tổng thanh toán:</span>
            <span className="text-2xl font-extrabold text-primary tracking-tight">
              {formatCurrency(finalAmount)}
            </span>
          </div>

          <CheckoutVoucherPanel
            subtotal={subtotal}
            shippingFee={shippingFee}
            items={checkoutItems}
            applied={appliedVoucher}
            enabled={subtotal > 0}
            walletEnabled={Boolean(user)}
            phone={isGuest ? form.shippingPhone : undefined}
            onApply={setAppliedVoucher}
            onClear={() => setAppliedVoucher(null)}
          />

          <p className="text-[11px] text-muted-foreground leading-relaxed border-t border-border/60 pt-3">
            <Lock className="mr-1 inline h-3 w-3" />
            Thanh toán bảo mật. Chúng tôi cam kết hỗ trợ đổi trả trong 7 ngày nếu sách lỗi.
          </p>
        </div>
      </div>

      {addressListModalOpen && (
        <AddressListModal
          open={addressListModalOpen}
          onClose={() => setAddressListModalOpen(false)}
          onSelectAddress={handleSelectAddress}
          selectedAddressId={selectedAddress?.id}
          defaultRecipientName={user?.fullName}
          defaultPhone={user?.phone || ''}
        />
      )}

      {mapModalOpen && (
        <AddressMapModal
          open={mapModalOpen}
          onClose={() => setMapModalOpen(false)}
          mode="checkout"
          addressToEdit={selectedAddress}
          defaultRecipientName={form.shippingName || user?.fullName}
          defaultPhone={form.shippingPhone || user?.phone || ''}
          onSaved={handleSelectAddress}
        />
      )}

      {/* Modal QR giả lập thanh toán chuyển khoản — hiện sau khi đặt hàng thành công */}
      {qrOrder && (
        <QrPaymentModal
          order={qrOrder}
          finalAmount={finalAmount}
          onDone={() => navigate(`/checkout/success/${qrOrder.id}`, { replace: true, state: { order: qrOrder } })}
        />
      )}
    </div>
  )
}