import { useEffect, useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Truck } from 'lucide-react'
import { errorMessage } from '@/api/client.ts'
import { vouchersApi } from '@/api/vouchers.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { AdminButton } from '@/features/admin/ui/AdminButton.tsx'
import { Badge } from '@/features/shared/ui/Badge.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { Field } from '@/features/shared/ui/Field.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { formatCurrency } from '@/lib/format.ts'
import { queryKeys } from '@/lib/query-keys.ts'

/**
 * Cấu hình vận chuyển — nền tảng cho mã miễn phí ship và ngưỡng free shipping.
 * Backend coi `freeShippingThreshold > 0` là đã bật ngưỡng, nên form chỉ cần một ô ngưỡng.
 */
export function VoucherShippingPanel() {
  const toast = useToast()
  const queryClient = useQueryClient()

  const settings = useQuery({
    queryKey: queryKeys.adminVoucherShipping,
    queryFn: () => vouchersApi.getShipping(),
  })

  const [enabled, setEnabled] = useState(false)
  const [flatFee, setFlatFee] = useState('')
  const [threshold, setThreshold] = useState('')
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [syncedFor, setSyncedFor] = useState<string | null>(null)

  const signature = settings.data ? JSON.stringify(settings.data) : null
  useEffect(() => {
    if (!signature || signature === syncedFor) return
    setSyncedFor(signature)
    setEnabled(settings.data!.enabled)
    setFlatFee(String(settings.data!.flatFee ?? 0))
    setThreshold(
      settings.data!.freeShippingThreshold ? String(settings.data!.freeShippingThreshold) : '',
    )
    setErrors({})
  }, [signature, syncedFor, settings.data])

  const save = useMutation({
    mutationFn: () =>
      vouchersApi.updateShipping({
        enabled,
        flatFee: Number(flatFee) || 0,
        freeShippingThreshold: threshold.trim() ? Number(threshold) : null,
      }),
    onSuccess: () => {
      toast.success('Đã lưu cấu hình vận chuyển')
      setSyncedFor(null)
      void queryClient.invalidateQueries({ queryKey: queryKeys.adminVoucherShipping })
    },
    onError: (error) => toast.error('Không lưu được cấu hình', errorMessage(error)),
  })

  if (settings.isLoading) {
    return <p className="py-8 text-center text-sm text-muted-foreground">Đang tải cấu hình vận chuyển…</p>
  }

  if (settings.isError) {
    return <ErrorState error={settings.error} onRetry={() => settings.refetch()} />
  }

  const fee = Number(flatFee)
  const thresholdValue = threshold.trim() ? Number(threshold) : null

  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    const next: Record<string, string> = {}
    if (!Number.isFinite(fee) || fee < 0) next.flatFee = 'Phí vận chuyển không được âm'
    if (threshold.trim() && (!Number.isFinite(thresholdValue) || (thresholdValue ?? 0) <= 0)) {
      next.threshold = 'Ngưỡng miễn phí phải lớn hơn 0'
    }
    setErrors(next)
    if (Object.keys(next).length > 0) return
    save.mutate()
  }

  return (
    <form onSubmit={onSubmit} className="max-w-2xl space-y-4">
      <div className="space-y-1">
        <h2 className="text-lg font-semibold">Vận chuyển</h2>
        <p className="text-sm text-muted-foreground">
          Phí ship được tính khi checkout và là mức trần cho mã miễn phí vận chuyển.
        </p>
      </div>

      <label
        htmlFor="shipping-enabled"
        className="flex cursor-pointer items-center justify-between gap-3 rounded-xl border bg-card p-3.5 shadow-2xs"
      >
        <span className="min-w-0">
          <span className="flex items-center gap-1.5 text-sm font-semibold">
            <Truck className="h-4 w-4 text-muted-foreground" /> Bật thu phí vận chuyển
          </span>
          <span className="mt-0.5 block text-xs text-muted-foreground">
            Tắt thì mọi đơn không cộng phí ship và mã miễn phí ship không có tác dụng.
          </span>
        </span>
        <span className="flex items-center gap-2">
          <Badge variant={enabled ? 'success' : 'secondary'}>{enabled ? 'Đang bật' : 'Đang tắt'}</Badge>
          <input
            id="shipping-enabled"
            type="checkbox"
            checked={enabled}
            onChange={(event) => setEnabled(event.target.checked)}
            className="h-4 w-4 rounded border-input text-primary"
          />
        </span>
      </label>

      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
        <Field
          label="Phí vận chuyển (VND)"
          htmlFor="shipping-flat-fee"
          error={errors.flatFee}
          hint="Cộng thẳng vào tổng đơn"
        >
          <Input
            id="shipping-flat-fee"
            type="number"
            min="0"
            value={flatFee}
            disabled={!enabled}
            onChange={(event) => setFlatFee(event.target.value)}
            className="h-10 rounded-xl"
          />
        </Field>
        <Field
          label="Ngưỡng miễn phí ship (VND)"
          htmlFor="shipping-threshold"
          error={errors.threshold}
          hint="Đơn đạt ngưỡng sẽ miễn phí ship. Để trống để không có ngưỡng."
        >
          <Input
            id="shipping-threshold"
            type="number"
            min="0"
            value={threshold}
            disabled={!enabled}
            onChange={(event) => setThreshold(event.target.value)}
            placeholder="Không có ngưỡng"
            className="h-10 rounded-xl"
          />
        </Field>
      </div>

      <div className="rounded-xl border border-dashed bg-muted/30 px-3 py-2.5 text-xs text-muted-foreground">
        Mô phỏng: đơn <strong className="text-foreground">{formatCurrency(300000)}</strong>
        {enabled
          ? thresholdValue != null && thresholdValue > 0 && 300000 >= thresholdValue
            ? ' đạt ngưỡng → phí ship 0đ.'
            : ` → phí ship ${formatCurrency(fee)}.`
          : ' → phí ship 0đ.'}
      </div>

      <div className="flex justify-end border-t pt-3">
        <AdminButton type="submit" loading={save.isPending} className="rounded-xl px-4 font-semibold">
          Lưu cấu hình
        </AdminButton>
      </div>
    </form>
  )
}