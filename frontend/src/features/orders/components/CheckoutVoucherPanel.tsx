import { useEffect, useRef, useState, type FormEvent } from 'react'
import { useMutation, useQuery } from '@tanstack/react-query'
import { Sparkles, TicketPercent, X } from 'lucide-react'
import { errorMessage } from '@/api/client.ts'
import { vouchersApi, type VoucherPreviewItem } from '@/api/vouchers.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { formatCurrency } from '@/lib/format.ts'
import { Button } from '@/features/shared/ui/Button.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { useToast } from '@/app/hooks/useToast.ts'
import { cn } from '@/lib/utils.ts'
import type { PublicVoucherResponse, VoucherValidationResponse } from '@/types/voucher.ts'

export interface CheckoutVoucherPanelProps {
  /** Tiền hàng trước giảm — cơ sở để server đánh giá mã. */
  subtotal: number
  /** Phí ship dự kiến — mã miễn phí ship phụ thuộc số này. */
  shippingFee: number
  /** Danh sách sách trong đơn để server kiểm tra phạm vi (scope) và BUY_X_GET_Y. */
  items?: VoucherPreviewItem[]
  applied: VoucherValidationResponse | null
  /** Panel đang hoạt động cho đơn này (áp dụng cho cả khách đã đăng nhập lẫn khách vãng lai). */
  enabled: boolean
  /** Khách đã đăng nhập — mới gọi ví (`/vouchers/mine`) và auto-apply qua `/best`. */
  walletEnabled: boolean
  /** SĐT người nhận — chỉ cần cho khách vãng lai để server đếm lượt dùng theo SĐT. */
  phone?: string
  onApply: (result: VoucherValidationResponse) => void
  onClear: () => void
}

interface VoucherHint {
  /** Số tiền còn thiếu để đạt điều kiện (hoặc lên bậc kế tiếp). */
  missing: number
  /** Câu chữ sau chữ "để được …". */
  label: string
}

/**
 * Gợi ý "Thêm X đ để được giảm Y" từ voucher ghim toàn site (public):
 * - Chưa đạt đơn tối thiểu → thêm để được áp mã (kèm % / giá trị giảm).
 * - Đã đạt bậc thấp của TIERED → thêm để lên bậc kế tiếp, hiển thị số tiền giảm thêm.
 */
function featuredVoucherHint(
  voucher: PublicVoucherResponse,
  subtotal: number,
): VoucherHint | null {
  if (subtotal <= 0) return null
  const minOrder = Number(voucher.minOrder ?? 0)
  if (subtotal < minOrder) {
    return {
      missing: minOrder - subtotal,
      label: `được áp mã ${voucher.code} — giảm ${voucher.valueLabel}`,
    }
  }
  if (voucher.type === 'TIERED' && voucher.tiers && voucher.tiers.length > 0) {
    const tiers = [...voucher.tiers].sort((a, b) => a.minOrder - b.minOrder)
    const current = [...tiers].reverse().find((tier) => subtotal >= tier.minOrder)
    const next = tiers.find((tier) => tier.minOrder > subtotal)
    if (next) {
      const extra = Math.max(next.discount - (current?.discount ?? 0), 0)
      return { missing: next.minOrder - subtotal, label: `giảm thêm ${formatCurrency(extra)}` }
    }
  }
  return null
}

/**
 * Ô chọn mã ở màn checkout.
 *
 * <p>Tự động áp mã tốt nhất khi đủ điều kiện (`/best` với khách đã đăng nhập,
 * voucher ghim `/featured` + `/validate` với khách vãng lai), kèm gợi ý
 * "Thêm X đ để được giảm Y" (kể cả bậc giảm TIERED). Ô nhập tay vẫn giữ cho
 * khách có mã từ nguồn ngoài; bấm gỡ mã thì thôi auto cho tới khi đổi đơn.
 */
export function CheckoutVoucherPanel({
  subtotal,
  shippingFee,
  items,
  applied,
  enabled,
  walletEnabled,
  phone,
  onApply,
  onClear,
}: CheckoutVoucherPanelProps) {
  const toast = useToast()
  const [code, setCode] = useState('')
  const [message, setMessage] = useState<string | null>(null)
  const itemsKey = (items ?? []).map((item) => `${item.bookId}:${item.quantity}`).join('|')

  const available = useQuery({
    queryKey: queryKeys.myVoucherSuggestions(subtotal, shippingFee, itemsKey),
    queryFn: () => vouchersApi.mine(subtotal, shippingFee, items),
    enabled: walletEnabled && enabled && subtotal > 0 && !applied,
  })

  // Voucher ghim toàn site — nguồn auto-apply cho khách vãng lai và gợi ý "mua thêm X"
  const featured = useQuery({
    queryKey: queryKeys.featuredVouchers,
    queryFn: () => vouchersApi.getFeatured(),
    staleTime: 5 * 60_000,
    retry: false,
  })

  // `onApply`/`onClear` thường là arrow function tạo mới mỗi render nên giữ qua ref: nếu đưa
  // trực tiếp vào deps của effect, mỗi lần setState sẽ validate lại và lặp vô hạn.
  const applyRef = useRef(onApply)
  const clearRef = useRef(onClear)
  useEffect(() => {
    applyRef.current = onApply
    clearRef.current = onClear
  }, [onApply, onClear])

  /** Khách chủ động gỡ/nhập mã → không auto-apply nữa cho tới khi đổi đơn. */
  const manualRef = useRef(false)
  const autoKeyRef = useRef<string | null>(null)
  const autoToastRef = useRef(false)

  // Đổi tổng đơn / phí ship / SĐT / danh sách sách → điều kiện auto-apply thay đổi, cho phép chạy lại
  useEffect(() => {
    manualRef.current = false
  }, [subtotal, shippingFee, phone, itemsKey])

  // Giá trị giảm phụ thuộc tổng đơn và danh sách sách: đổi giỏ phải tính lại, nếu không mã
  // có thể vô hiệu hoặc sai phạm vi. Server vẫn kiểm tra lại lúc đặt hàng.
  const appliedCode = applied?.code ?? null
  useEffect(() => {
    if (!appliedCode || subtotal <= 0) return
    let cancelled = false
    void vouchersApi
      .validate(appliedCode, subtotal, shippingFee, phone, items)
      .then((result) => {
        if (cancelled) return
        if (result.valid) {
          applyRef.current(result)
          setMessage(null)
        } else {
          clearRef.current()
          setMessage(result.message)
        }
      })
      .catch(() => undefined)
    return () => {
      cancelled = true
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [appliedCode, subtotal, shippingFee, enabled, phone, itemsKey])

  const announceAuto = (result: VoucherValidationResponse) => {
    applyRef.current(result)
    if (!autoToastRef.current) {
      autoToastRef.current = true
      toast.success(
        'Đã tự động áp dụng mã giảm giá',
        `${result.code} — bạn được giảm ${formatCurrency(result.discountAmount)}`,
      )
    }
  }

  // Auto-apply: đã đăng nhập → server chọn mã tốt nhất (kể cả trong ví);
  // khách vãng lai → validate voucher ghim toàn site (public).
  useEffect(() => {
    if (applied || manualRef.current || subtotal <= 0) return
    // SĐT chỉ dùng cho khách và chỉ tính khi đủ độ dài (tránh validate theo từng phím gõ)
    const phoneKey = phone && phone.length >= 9 ? phone : ''
    const autoKey = walletEnabled
      ? `${subtotal}|${shippingFee}|${itemsKey}`
      : `${subtotal}|${shippingFee}|${phoneKey}|${itemsKey}`
    if (autoKeyRef.current === autoKey) return

    if (walletEnabled) {
      autoKeyRef.current = autoKey
      let cancelled = false
      void vouchersApi
        .best(subtotal, shippingFee, true, items)
        .then((result) => {
          if (cancelled || !result.valid || !result.code) return
          announceAuto(result)
        })
        .catch(() => {
          autoKeyRef.current = null
        })
      return () => {
        cancelled = true
      }
    }

    const voucher = featured.data?.[0]
    if (!voucher) {
      // Featured chưa nạp xong → chạy lại khi có dữ liệu (dep featured.data)
      if (featured.isFetched) autoKeyRef.current = autoKey
      return
    }
    if (Number(voucher.minOrder ?? 0) > subtotal) {
      // Chưa đủ đơn tối thiểu → hiển thị gợi ý "mua thêm X" thay vì áp mã
      autoKeyRef.current = autoKey
      return
    }
    autoKeyRef.current = autoKey
    let cancelled = false
    void vouchersApi
      .validate(voucher.code, subtotal, shippingFee, phone, items)
      .then((result) => {
        if (cancelled || !result.valid || !result.code) return
        announceAuto(result)
      })
      .catch(() => {
        autoKeyRef.current = null
      })
    return () => {
      cancelled = true
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [enabled, walletEnabled, applied, subtotal, shippingFee, phone, itemsKey, featured.data, featured.isFetched])

  const validate = useMutation({
    mutationFn: (input: string) => vouchersApi.validate(input, subtotal, shippingFee, phone, items),
    onSuccess: (result) => {
      if (!result.valid) {
        manualRef.current = true
        onClear()
        setMessage(result.message)
        return
      }
      setMessage(null)
      setCode('')
      onApply(result)
      toast.success('Áp mã giảm giá thành công!', `Bạn được giảm ${formatCurrency(result.discountAmount)}`)
    },
    onError: (error) => {
      manualRef.current = true
      onClear()
      setMessage(errorMessage(error))
    },
  })

  const applyBest = useMutation({
    mutationFn: () => vouchersApi.best(subtotal, shippingFee, true, items),
    onSuccess: (result) => {
      if (!result.valid || !result.code) {
        setMessage(result.message || 'Chưa có mã nào dùng được cho đơn này.')
        return
      }
      setMessage(null)
      onApply(result)
      toast.success('Đã áp mã tốt nhất', result.code)
    },
    onError: (error) => setMessage(errorMessage(error)),
  })

  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    const trimmed = code.trim().toUpperCase()
    if (!trimmed) return
    manualRef.current = true
    validate.mutate(trimmed)
  }

  const matchedFeatured =
    applied && featured.data?.find((v) => v.code === applied.code)
  const matchedMaxDiscount =
    matchedFeatured?.maxDiscount != null && Number(matchedFeatured.maxDiscount) > 0
      ? Number(matchedFeatured.maxDiscount)
      : null

  if (applied) {
    return (
      <div className="space-y-2 border-t border-border/60 pt-3">
        <p className="text-[11px] font-bold uppercase tracking-wider text-muted-foreground">Mã giảm giá</p>
        <div className="flex items-center justify-between gap-2 rounded-lg border border-emerald-300/60 bg-emerald-50 px-3 py-2 dark:border-emerald-900 dark:bg-emerald-950/30">
          <span className="flex min-w-0 items-center gap-1.5 text-xs font-semibold text-emerald-700 dark:text-emerald-300">
            <TicketPercent className="h-3.5 w-3.5 shrink-0" />
            <span className="truncate">{applied.code}</span>
            <span className="shrink-0 font-normal">
              — giảm {formatCurrency(applied.discountAmount)}
              {matchedMaxDiscount != null && applied.discountAmount >= matchedMaxDiscount
                ? ` (tối đa ${formatCurrency(matchedMaxDiscount)})`
                : ''}
            </span>
          </span>
          <button
            type="button"
            onClick={() => {
              manualRef.current = true
              onClear()
              setMessage(null)
            }}
            className="shrink-0 cursor-pointer rounded p-0.5 text-muted-foreground transition-colors hover:text-foreground"
            aria-label="Gỡ mã giảm giá"
          >
            <X className="h-3.5 w-3.5" />
          </button>
        </div>
        {message && <p className="text-[11px] text-destructive">{message}</p>}
      </div>
    )
  }

  const suggestions = (available.data ?? []).slice(0, 4)
  const hintVoucher = featured.data?.[0] ?? null
  const hint = hintVoucher ? featuredVoucherHint(hintVoucher, subtotal) : null

  return (
    <div className="space-y-2 border-t border-border/60 pt-3">
      <div className="flex items-center justify-between gap-2">
        <p className="text-[11px] font-bold uppercase tracking-wider text-muted-foreground">Mã giảm giá</p>
        {walletEnabled && enabled && suggestions.length > 0 && (
          <button
            type="button"
            onClick={() => applyBest.mutate()}
            disabled={applyBest.isPending}
            className="flex cursor-pointer items-center gap-1 text-[11px] font-semibold text-primary transition-opacity hover:opacity-80 disabled:cursor-not-allowed disabled:opacity-50"
          >
            <Sparkles className="h-3 w-3" /> Áp mã tốt nhất
          </button>
        )}
      </div>

      {/* Gợi ý chủ động: thêm tiền để được giảm (đơn tối thiểu / bậc TIERED) */}
      {hint && (
        <div className="flex items-start gap-1.5 rounded-lg border border-dashed border-amber-400/70 bg-amber-50 px-2.5 py-2 text-[11px] font-semibold leading-relaxed text-amber-700 dark:border-amber-500/40 dark:bg-amber-500/10 dark:text-amber-300">
          <TicketPercent className="mt-0.5 h-3.5 w-3.5 shrink-0" />
          <span>
            Thêm <strong>{formatCurrency(hint.missing)}</strong> để được {hint.label}
          </span>
        </div>
      )}

      <form className="flex gap-2" onSubmit={onSubmit}>
        <Input
          value={code}
          onChange={(event) => setCode(event.target.value.toUpperCase())}
          placeholder="Nhập mã (VD: WELCOME10)"
          aria-label="Mã giảm giá"
          className="h-9 rounded-lg text-xs uppercase"
          maxLength={50}
        />
        <Button
          type="submit"
          variant="outline"
          size="sm"
          loading={validate.isPending}
          className="h-9 shrink-0 rounded-lg px-3 text-xs"
        >
          Áp dụng
        </Button>
      </form>

      {message && <p className="text-[11px] text-destructive">{message}</p>}

      {suggestions.length > 0 && (
        <ul className="space-y-1.5">
          {suggestions.map((item) => (
            <li key={item.code}>
              <button
                type="button"
                onClick={() => validate.mutate(item.code ?? '')}
                disabled={!item.code || validate.isPending}
                className={cn(
                  'flex w-full cursor-pointer items-center justify-between gap-2 rounded-lg border px-2.5 py-1.5 text-left transition-colors',
                  'border-dashed hover:border-primary/50 hover:bg-primary/5',
                )}
              >
                <span className="min-w-0">
                  <span className="block font-mono text-xs font-bold">{item.code}</span>
                  <span className="block truncate text-[10px] text-muted-foreground">{item.message}</span>
                </span>
                <span className="shrink-0 text-xs font-semibold text-emerald-600">
                  −{formatCurrency(item.discountAmount)}
                </span>
              </button>
            </li>
          ))}
        </ul>
      )}

      {walletEnabled && enabled && !available.isLoading && suggestions.length === 0 && !hint && (
        <p className="text-[10px] leading-relaxed text-muted-foreground">
          Bạn chưa có mã nào dùng được cho đơn này. Thử mã khác hoặc kiểm tra lại số lượng sách.
        </p>
      )}
    </div>
  )
}
