import { useEffect, useMemo, useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertTriangle, Plus, Search, Trash2, X } from 'lucide-react'
import { errorMessage } from '@/api/client.ts'
import { authorsApi, categoriesApi } from '@/api/catalog.ts'
import { booksApi } from '@/api/books.ts'
import { vouchersApi } from '@/api/vouchers.ts'
import { useDebounce } from '@/app/hooks/useDebounce.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { AdminButton } from '@/features/admin/ui/AdminButton.tsx'
import { Dialog } from '@/features/shared/ui/Dialog.tsx'
import { Field } from '@/features/shared/ui/Field.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { Select } from '@/features/shared/ui/Select.tsx'
import { formatCurrency } from '@/lib/format.ts'
import { cn } from '@/lib/utils.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import type {
  VoucherResponse,
  VoucherScopeRequest,
  VoucherScopeType,
  VoucherTier,
  VoucherType,
  VoucherUpsertRequest,
} from '@/types/voucher.ts'
import { fromLocalInput, toLocalInput, voucherTypeMeta } from './voucher-admin-ui.tsx'

const CODE_REGEX = /^[A-Za-z0-9_-]{2,50}$/

const TYPE_OPTIONS: { value: VoucherType; label: string; hint: string }[] = [
  { value: 'PERCENT', label: 'Giảm theo %', hint: 'Ví dụ 10% cho đơn từ 200k' },
  { value: 'FIXED', label: 'Số tiền cố định', hint: 'Trừ thẳng số tiền, ví dụ 50.000đ' },
  { value: 'FREE_SHIPPING', label: 'Miễn phí vận chuyển', hint: 'Trừ phí ship của đơn' },
  { value: 'TIERED', label: 'Giảm theo bậc', hint: 'Đơn càng lớn giảm càng nhiều' },
  { value: 'BUY_X_GET_Y', label: 'Mua X tặng Y%', hint: 'Mua đủ số lượng sẽ được giảm' },
]

interface TierRow extends VoucherTier {
  key: string
}

interface ScopeRow extends VoucherScopeRequest {
  key: string
  name: string
}

interface FormState {
  code: string
  type: VoucherType
  value: string
  minOrder: string
  maxDiscount: string
  startsAt: string
  expiresAt: string
  usageLimit: string
  perUserLimit: string
  maxDiscountPerUser: string
  budgetAmount: string
  buyXQuantity: string
  priority: string
  active: boolean
  firstOrderOnly: boolean
  claimable: boolean
  stackable: boolean
  exclusive: boolean
}

const EMPTY_FORM: FormState = {
  code: '',
  type: 'PERCENT',
  value: '',
  minOrder: '',
  maxDiscount: '',
  startsAt: toLocalInput(new Date().toISOString()),
  expiresAt: toLocalInput(new Date(Date.now() + 30 * 24 * 3600 * 1000).toISOString()),
  usageLimit: '',
  perUserLimit: '1',
  maxDiscountPerUser: '',
  budgetAmount: '',
  buyXQuantity: '2',
  priority: '0',
  active: true,
  firstOrderOnly: false,
  claimable: false,
  stackable: false,
  exclusive: false,
}

let rowSeq = 0
const nextKey = () => `row-${(rowSeq += 1)}`

function defaultForm(voucher: VoucherResponse): FormState {
  return {
    code: voucher.code,
    type: voucher.type,
    value: voucher.type === 'FREE_SHIPPING' || voucher.type === 'TIERED' ? '' : String(voucher.value),
    minOrder: voucher.minOrder ? String(voucher.minOrder) : '',
    maxDiscount: voucher.maxDiscount ? String(voucher.maxDiscount) : '',
    startsAt: toLocalInput(voucher.startsAt),
    expiresAt: toLocalInput(voucher.expiresAt),
    usageLimit: voucher.usageLimit ? String(voucher.usageLimit) : '',
    perUserLimit: String(voucher.perUserLimit || 1),
    maxDiscountPerUser: voucher.maxDiscountPerUser ? String(voucher.maxDiscountPerUser) : '',
    budgetAmount: voucher.budgetAmount ? String(voucher.budgetAmount) : '',
    buyXQuantity: voucher.buyXQuantity ? String(voucher.buyXQuantity) : '2',
    priority: String(voucher.priority ?? 0),
    active: voucher.active,
    firstOrderOnly: voucher.firstOrderOnly,
    claimable: voucher.claimable,
    stackable: voucher.stackable,
    exclusive: voucher.exclusive,
  }
}

function numberOrNull(raw: string): number | null {
  const trimmed = raw.trim()
  if (!trimmed) return null
  const parsed = Number(trimmed)
  return Number.isFinite(parsed) ? parsed : null
}

export interface VoucherFormDialogProps {
  open: boolean
  editing: VoucherResponse | null
  onClose: () => void
}

export function VoucherFormDialog({ open, editing, onClose }: VoucherFormDialogProps) {
  const toast = useToast()
  const queryClient = useQueryClient()

  const [form, setForm] = useState<FormState>(EMPTY_FORM)
  const [tiers, setTiers] = useState<TierRow[]>([])
  const [scopes, setScopes] = useState<ScopeRow[]>([])
  const [errors, setErrors] = useState<Record<string, string>>({})

  // Sửa mã cần thêm phạm vi; list response không có phần này.
  const detail = useQuery({
    queryKey: queryKeys.adminVoucherDetail(editing?.id ?? 'new'),
    queryFn: () => vouchersApi.get(editing!.id),
    enabled: open && Boolean(editing),
  })

  useEffect(() => {
    if (!open) return
    setErrors({})
    setForm(editing ? defaultForm(editing) : EMPTY_FORM)
    setTiers([])
    setScopes([])
  }, [open, editing])

  useEffect(() => {
    const data = detail.data
    if (!data) return
    setTiers(
      (data.voucher.tiers ?? []).map((tier) => ({ ...tier, key: nextKey() })),
    )
    setScopes(data.scopes.map((scope) => ({ ...scope, key: nextKey(), name: scope.targetName })))
  }, [detail.data])

  const setField = <K extends keyof FormState>(key: K, value: FormState[K]) => {
    setForm((current) => ({ ...current, [key]: value }))
  }

  const save = useMutation({
    mutationFn: (payload: VoucherUpsertRequest) =>
      editing ? vouchersApi.update(editing.id, payload) : vouchersApi.create(payload),
    onSuccess: () => {
      toast.success(editing ? 'Đã cập nhật mã giảm giá' : 'Đã tạo mã giảm giá')
      void queryClient.invalidateQueries({ queryKey: ['vouchers'] })
      onClose()
    },
    onError: (error) => toast.error('Không lưu được mã giảm giá', errorMessage(error)),
  })

  const typeMeta = voucherTypeMeta(form.type)
  const usesValue = form.type === 'PERCENT' || form.type === 'FIXED' || form.type === 'BUY_X_GET_Y'

  const buildPayload = (): VoucherUpsertRequest => ({
    code: form.code.trim().toUpperCase(),
    type: form.type,
    value: usesValue ? Number(form.value) : 0,
    minOrder: numberOrNull(form.minOrder) ?? 0,
    maxDiscount: numberOrNull(form.maxDiscount) ?? undefined,
    startsAt: fromLocalInput(form.startsAt),
    expiresAt: fromLocalInput(form.expiresAt),
    usageLimit: numberOrNull(form.usageLimit),
    active: form.active,
    perUserLimit: Math.max(1, Number(form.perUserLimit) || 1),
    maxDiscountPerUser: numberOrNull(form.maxDiscountPerUser),
    budgetAmount: numberOrNull(form.budgetAmount),
    tiers:
      form.type === 'TIERED'
        ? tiers
            .map((tier) => ({ minOrder: Number(tier.minOrder) || 0, discount: Number(tier.discount) || 0 }))
            .sort((a, b) => a.minOrder - b.minOrder)
        : undefined,
    buyXQuantity: form.type === 'BUY_X_GET_Y' ? Number(form.buyXQuantity) : null,
    firstOrderOnly: form.firstOrderOnly,
    claimable: form.claimable,
    stackable: form.stackable && !form.exclusive,
    exclusive: form.exclusive,
    priority: Number(form.priority) || 0,
    scopes: scopes.map((scope) => ({ type: scope.type, targetId: scope.targetId })),
  })

  const validate = (): Record<string, string> => {
    const next: Record<string, string> = {}

    if (!CODE_REGEX.test(form.code.trim())) next.code = 'Mã chỉ gồm chữ/số/‑/_ , 2–50 ký tự'
    if (usesValue) {
      const value = Number(form.value)
      if (!form.value || !Number.isFinite(value) || value <= 0) next.value = 'Giá trị giảm phải > 0'
      else if ((form.type === 'PERCENT' || form.type === 'BUY_X_GET_Y') && value > 100) {
        next.value = 'Phần trăm không được vượt quá 100%'
      }
    }
    if (form.type === 'BUY_X_GET_Y' && (Number(form.buyXQuantity) < 2 || !Number.isInteger(Number(form.buyXQuantity)))) {
      next.buyXQuantity = 'Số lượng mua tối thiểu phải là số nguyên từ 2 trở lên'
    }
    if (form.type === 'TIERED') {
      if (tiers.length === 0) next.tiers = 'Cần ít nhất một bậc giảm'
      const seen = new Set<number>()
      for (const tier of tiers) {
        const minOrder = Number(tier.minOrder)
        const discount = Number(tier.discount)
        if (!Number.isFinite(minOrder) || minOrder < 0 || !Number.isFinite(discount) || discount < 0) {
          next.tiers = 'Mỗi bậc cần minOrder và discount ≥ 0'
          break
        }
        if (seen.has(minOrder)) {
          next.tiers = 'Các bậc không được trùng ngưỡng minOrder'
          break
        }
        seen.add(minOrder)
      }
    }

    const minOrder = numberOrNull(form.minOrder)
    if (form.minOrder.trim() && (minOrder == null || minOrder < 0)) next.minOrder = 'Đơn tối thiểu không âm'
    const maxDiscount = numberOrNull(form.maxDiscount)
    if (form.maxDiscount.trim() && (maxDiscount == null || maxDiscount <= 0)) {
      next.maxDiscount = 'Giảm tối đa phải > 0'
    }
    const maxPerUser = numberOrNull(form.maxDiscountPerUser)
    if (form.maxDiscountPerUser.trim() && (maxPerUser == null || maxPerUser <= 0)) {
      next.maxDiscountPerUser = 'Trần mỗi khách phải > 0'
    }
    const budget = numberOrNull(form.budgetAmount)
    if (form.budgetAmount.trim() && (budget == null || budget <= 0)) next.budgetAmount = 'Ngân sách phải > 0'

    if (!form.startsAt) next.startsAt = 'Chọn ngày bắt đầu'
    if (!form.expiresAt) next.expiresAt = 'Chọn ngày hết hạn'
    if (form.startsAt && form.expiresAt && new Date(form.startsAt) >= new Date(form.expiresAt)) {
      next.expiresAt = 'Ngày hết hạn phải sau ngày bắt đầu'
    }

    const usageLimit = numberOrNull(form.usageLimit)
    if (form.usageLimit.trim() && (usageLimit == null || !Number.isInteger(usageLimit) || usageLimit <= 0)) {
      next.usageLimit = 'Giới hạn phải là số nguyên dương'
    }
    if (Number(form.perUserLimit) < 1) next.perUserLimit = 'Tối thiểu 1 lượt mỗi khách'
    if (Number(form.priority) < 0) next.priority = 'Ưu tiên không được âm'

    const scopeKeys = new Set(scopes.map((scope) => `${scope.type}:${scope.targetId}`))
    if (scopeKeys.size !== scopes.length) next.scopes = 'Phạm vi áp dụng bị trùng'

    return next
  }

  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    const nextErrors = validate()
    setErrors(nextErrors)
    if (Object.keys(nextErrors).length > 0) return
    save.mutate(buildPayload())
  }

  const budgetPreview = numberOrNull(form.budgetAmount)

  return (
    <Dialog
      open={open}
      onClose={onClose}
      title={editing ? `Sửa mã ${editing.code}` : 'Thêm mã giảm giá'}
      description="Cấu hình đầy đủ cho chiến dịch: giảm, phạm vi áp dụng và ngân sách."
      className="max-w-3xl"
    >
      <form onSubmit={onSubmit} className="space-y-5" noValidate>
        {/* ------------------ Thông tin chung ------------------ */}
        <Section title="Thông tin chung">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <Field label="Mã giảm giá" htmlFor="voucher-code" error={errors.code} required hint="Chữ/số, 2–50 ký tự, tự động in hoa">
              <Input
                id="voucher-code"
                value={form.code}
                onChange={(event) => setField('code', event.target.value.toUpperCase())}
                placeholder="SUMMER10"
                disabled={Boolean(editing)}
                className="h-10 rounded-xl font-mono uppercase"
              />
            </Field>
            <Field label="Loại mã" htmlFor="voucher-type" required hint={typeMeta.label}>
              <Select
                id="voucher-type"
                value={form.type}
                onChange={(event) => setField('type', event.target.value as VoucherType)}
                className="h-10 rounded-xl"
              >
                {TYPE_OPTIONS.map((option) => (
                  <option key={option.value} value={option.value}>
                    {option.label}
                  </option>
                ))}
              </Select>
            </Field>
          </div>

          {usesValue && (
            <Field
              label={
                form.type === 'PERCENT'
                  ? 'Tỉ lệ giảm (%)'
                  : form.type === 'FIXED'
                    ? 'Số tiền giảm (VND)'
                    : 'Mức giảm sau khi đủ số lượng (%)'
              }
              htmlFor="voucher-value"
              error={errors.value}
              required
            >
              <Input
                id="voucher-value"
                type="number"
                min="1"
                max={form.type === 'FIXED' ? undefined : '100'}
                value={form.value}
                onChange={(event) => setField('value', event.target.value)}
                placeholder={form.type === 'FIXED' ? '50000' : '10'}
                className="h-10 rounded-xl"
              />
            </Field>
          )}

          {form.type === 'BUY_X_GET_Y' && (
            <Field
              label="Số lượng tối thiểu (mua X)"
              htmlFor="voucher-buy-x"
              error={errors.buyXQuantity}
              required
              hint="Ví dụ mua 2 giảm 20% cho phần giá trị phát sinh."
            >
              <Input
                id="voucher-buy-x"
                type="number"
                min="2"
                value={form.buyXQuantity}
                onChange={(event) => setField('buyXQuantity', event.target.value)}
                className="h-10 rounded-xl"
              />
            </Field>
          )}

          {form.type === 'FREE_SHIPPING' && (
            <p className="rounded-lg border border-dashed bg-muted/40 px-3 py-2 text-xs text-muted-foreground">
              Mã miễn phí vận chuyển trừ đúng phí ship của đơn (tối đa bằng phí ship đang cấu hình).
            </p>
          )}

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <Field label="Đơn tối thiểu (VND)" htmlFor="voucher-min-order" error={errors.minOrder}>
              <Input
                id="voucher-min-order"
                type="number"
                min="0"
                value={form.minOrder}
                onChange={(event) => setField('minOrder', event.target.value)}
                placeholder="0"
                className="h-10 rounded-xl"
              />
            </Field>
            {form.type !== 'FREE_SHIPPING' && (
              <Field
                label="Giảm tối đa mỗi đơn (VND)"
                htmlFor="voucher-max-discount"
                error={errors.maxDiscount}
                hint="Để trống nếu không giới hạn"
              >
                <Input
                  id="voucher-max-discount"
                  type="number"
                  min="0"
                  value={form.maxDiscount}
                  onChange={(event) => setField('maxDiscount', event.target.value)}
                  placeholder="Không giới hạn"
                  className="h-10 rounded-xl"
                />
              </Field>
            )}
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <Field label="Bắt đầu" htmlFor="voucher-starts" error={errors.startsAt} required>
              <Input
                id="voucher-starts"
                type="datetime-local"
                value={form.startsAt}
                onChange={(event) => setField('startsAt', event.target.value)}
                className="h-10 rounded-xl text-xs"
              />
            </Field>
            <Field label="Hết hạn" htmlFor="voucher-expires" error={errors.expiresAt} required>
              <Input
                id="voucher-expires"
                type="datetime-local"
                value={form.expiresAt}
                onChange={(event) => setField('expiresAt', event.target.value)}
                className="h-10 rounded-xl text-xs"
              />
            </Field>
          </div>
        </Section>

        {/* ------------------ Bậc giảm ------------------ */}
        {form.type === 'TIERED' && (
          <Section title="Các bậc giảm" error={errors.tiers}>
            <p className="text-xs text-muted-foreground">
              Hệ thống lấy bậc cao nhất mà đơn đạt. Ngưỡng phải tăng dần và không trùng nhau.
            </p>
            <div className="space-y-2">
              {tiers.map((tier, index) => (
                <div key={tier.key} className="flex items-end gap-2">
                  <Field label={`Đơn từ (VND)`} className="flex-1">
                    <Input
                      type="number"
                      min="0"
                      value={tier.minOrder}
                      onChange={(event) =>
                        setTiers((rows) =>
                          rows.map((row, i) => (i === index ? { ...row, minOrder: Number(event.target.value) } : row)),
                        )
                      }
                      className="h-10 rounded-xl"
                    />
                  </Field>
                  <Field label="Giảm (VND)" className="flex-1">
                    <Input
                      type="number"
                      min="0"
                      value={tier.discount}
                      onChange={(event) =>
                        setTiers((rows) =>
                          rows.map((row, i) => (i === index ? { ...row, discount: Number(event.target.value) } : row)),
                        )
                      }
                      className="h-10 rounded-xl"
                    />
                  </Field>
                  <AdminButton
                    variant="ghost"
                    size="icon"
                    aria-label="Xoá bậc"
                    className="h-10 w-10 rounded-xl text-destructive"
                    onClick={() => setTiers((rows) => rows.filter((_, i) => i !== index))}
                  >
                    <Trash2 className="h-4 w-4" />
                  </AdminButton>
                </div>
              ))}
              <AdminButton
                variant="outline"
                size="sm"
                className="h-9 rounded-xl"
                onClick={() => setTiers((rows) => [...rows, { key: nextKey(), minOrder: 0, discount: 0 }])}
              >
                <Plus className="mr-1 h-3.5 w-3.5" /> Thêm bậc
              </AdminButton>
            </div>
          </Section>
        )}

        {/* ------------------ Phạm vi áp dụng ------------------ */}
        <Section title="Phạm vi áp dụng" error={errors.scopes}>
          <p className="text-xs text-muted-foreground">
            Để trống nghĩa là áp dụng cho toàn bộ đơn. Có phạm vi thì chỉ tính tiền hàng thuộc phạm vi đó.
          </p>
          {scopes.length > 0 && (
            <ul className="flex flex-wrap gap-1.5">
              {scopes.map((scope) => (
                <li
                  key={scope.key}
                  className="inline-flex items-center gap-1.5 rounded-full border bg-muted/40 py-1 pl-2.5 pr-1 text-xs"
                >
                  <span className="font-medium">{scope.name}</span>
                  <span className="text-[10px] uppercase tracking-wide text-muted-foreground">
                    {scope.type}
                  </span>
                  <button
                    type="button"
                    aria-label={`Bỏ phạm vi ${scope.name}`}
                    onClick={() => setScopes((rows) => rows.filter((row) => row.key !== scope.key))}
                    className="rounded-full p-0.5 text-muted-foreground transition-colors hover:bg-muted hover:text-foreground"
                  >
                    <X className="h-3 w-3" />
                  </button>
                </li>
              ))}
            </ul>
          )}
          <ScopePicker
            active={open}
            existing={scopes}
            onAdd={(row) => setScopes((rows) => [...rows, { ...row, key: nextKey() }])}
          />
        </Section>

        {/* ------------------ Giới hạn & ngân sách ------------------ */}
        <Section title="Giới hạn & ngân sách">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <Field
              label="Tổng lượt dùng"
              htmlFor="voucher-usage-limit"
              error={errors.usageLimit}
              hint="Để trống nếu không giới hạn"
            >
              <Input
                id="voucher-usage-limit"
                type="number"
                min="1"
                value={form.usageLimit}
                onChange={(event) => setField('usageLimit', event.target.value)}
                placeholder="Không giới hạn"
                className="h-10 rounded-xl"
              />
            </Field>
            <Field
              label="Lượt mỗi khách"
              htmlFor="voucher-per-user"
              error={errors.perUserLimit}
              hint="1 = mỗi khách dùng một lần"
            >
              <Input
                id="voucher-per-user"
                type="number"
                min="1"
                value={form.perUserLimit}
                onChange={(event) => setField('perUserLimit', event.target.value)}
                className="h-10 rounded-xl"
              />
            </Field>
            <Field
              label="Trần giảm mỗi khách (VND)"
              htmlFor="voucher-max-per-user"
              error={errors.maxDiscountPerUser}
              hint="Để trống nếu không giới hạn"
            >
              <Input
                id="voucher-max-per-user"
                type="number"
                min="0"
                value={form.maxDiscountPerUser}
                onChange={(event) => setField('maxDiscountPerUser', event.target.value)}
                placeholder="Không giới hạn"
                className="h-10 rounded-xl"
              />
            </Field>
            <Field
              label="Ngân sách chiết khấu (VND)"
              htmlFor="voucher-budget"
              error={errors.budgetAmount}
              hint={
                budgetPreview
                  ? `Tổng chiết khấu tối đa ${formatCurrency(budgetPreview)}`
                  : 'Để trống nếu không theo dõi ngân sách'
              }
            >
              <Input
                id="voucher-budget"
                type="number"
                min="0"
                value={form.budgetAmount}
                onChange={(event) => setField('budgetAmount', event.target.value)}
                placeholder="Không giới hạn"
                className="h-10 rounded-xl"
              />
            </Field>
          </div>
        </Section>

        {/* ------------------ Cờ chiến dịch ------------------ */}
        <Section title="Cờ chiến dịch">
          <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-2">
            <Checkbox
              id="voucher-first-order"
              checked={form.firstOrderOnly}
              onChange={(checked) => setField('firstOrderOnly', checked)}
              label="Chỉ đơn đầu tiên"
              hint="Chỉ khách chưa từng có đơn mới dùng được"
            />
            <Checkbox
              id="voucher-claimable"
              checked={form.claimable}
              onChange={(checked) => setField('claimable', checked)}
              label="Cho phép nhận vào ví"
              hint="Khách tự nhận mã, hạn dùng theo ví"
            />
            <Checkbox
              id="voucher-stackable"
              checked={form.stackable}
              disabled={form.exclusive}
              onChange={(checked) => setField('stackable', checked)}
              label="Cộng dồn với mã khác"
              hint="Cho phép khách dùng cùng mã khác"
            />
            <Checkbox
              id="voucher-exclusive"
              checked={form.exclusive}
              onChange={(checked) => setField('exclusive', checked)}
              label="Độc quyền"
              hint="Không dùng cùng mã khác — tự bỏ cờ cộng dồn"
            />
            <Checkbox
              id="voucher-active"
              checked={form.active}
              onChange={(checked) => setField('active', checked)}
              label="Kích hoạt ngay"
              hint="Tắt nếu muốn soạn trước khi chạy"
            />
          </div>
          <Field label="Ưu tiên" htmlFor="voucher-priority" error={errors.priority} hint="Số lớn hơn được xếp trước khi nhiều mã cùng hợp lệ">
            <Input
              id="voucher-priority"
              type="number"
              min="0"
              value={form.priority}
              onChange={(event) => setField('priority', event.target.value)}
              className="h-10 rounded-xl"
            />
          </Field>
          {form.exclusive && form.stackable && (
            <p className="flex items-center gap-1.5 text-xs text-amber-600">
              <AlertTriangle className="h-3.5 w-3.5" /> Đang bật cả độc quyền và cộng dồn — hệ thống sẽ bỏ cộng dồn.
            </p>
          )}
        </Section>

        <div className="flex justify-end gap-2 border-t pt-3">
          <AdminButton variant="ghost" onClick={onClose} className="rounded-xl">
            Huỷ
          </AdminButton>
          <AdminButton type="submit" loading={save.isPending} className="rounded-xl px-4 font-semibold">
            {editing ? 'Lưu thay đổi' : 'Tạo mã'}
          </AdminButton>
        </div>
      </form>
    </Dialog>
  )
}

/* ------------------------------------------------------------------ */

function Section({
  title,
  error,
  children,
}: {
  title: string
  error?: string
  children: React.ReactNode
}) {
  return (
    <fieldset className="space-y-3 rounded-xl border bg-muted/20 p-3.5">
      <legend className="px-1 text-xs font-bold uppercase tracking-wide text-muted-foreground">{title}</legend>
      {children}
      {error && (
        <p className="text-xs font-medium text-destructive" role="alert">
          {error}
        </p>
      )}
    </fieldset>
  )
}

function Checkbox({
  id,
  checked,
  onChange,
  label,
  hint,
  disabled,
}: {
  id: string
  checked: boolean
  onChange: (checked: boolean) => void
  label: string
  hint?: string
  disabled?: boolean
}) {
  return (
    <label
      htmlFor={id}
      className={cn(
        'flex cursor-pointer items-start gap-2.5 rounded-lg border px-3 py-2.5 transition-colors',
        checked ? 'border-primary/40 bg-primary/5' : 'hover:bg-muted/50',
        disabled && 'cursor-not-allowed opacity-50',
      )}
    >
      <input
        id={id}
        type="checkbox"
        checked={checked}
        disabled={disabled}
        onChange={(event) => onChange(event.target.checked)}
        className="mt-0.5 h-4 w-4 shrink-0 rounded border-input text-primary"
      />
      <span className="min-w-0">
        <span className="block text-sm font-medium leading-tight">{label}</span>
        {hint && <span className="mt-0.5 block text-[11px] leading-snug text-muted-foreground">{hint}</span>}
      </span>
    </label>
  )
}

/**
 * Chọn đối tượng cho phạm vi. Danh mục tải hết rồi lọc tại client (vài chục bản ghi); sách và tác giả
 * gọi API tìm kiếm chỉ khi admin đã gõ, tránh kéo cả catalog về.
 */
function ScopePicker({
  active,
  existing,
  onAdd,
}: {
  active: boolean
  existing: ScopeRow[]
  onAdd: (row: { type: VoucherScopeType; targetId: string; name: string }) => void
}) {
  const [type, setType] = useState<VoucherScopeType>('CATEGORY')
  const [term, setTerm] = useState('')
  const debounced = useDebounce(term, 300)
  const keyword = debounced.trim()

  const taken = useMemo(
    () => new Set(existing.map((scope) => `${scope.type}:${scope.targetId}`)),
    [existing],
  )

  const targets = useQuery({
    queryKey: ['vouchers', 'scope-targets', type, keyword],
    queryFn: async () => {
      if (type === 'CATEGORY') {
        const list = await categoriesApi.list()
        return list.map((item) => ({ id: item.id, label: item.name }))
      }
      if (type === 'AUTHOR') {
        const page = await authorsApi.search({ query: keyword || undefined, page: 1, size: 20 })
        return page.items.map((item) => ({ id: item.id, label: item.name }))
      }
      const page = await booksApi.browse({ q: keyword || undefined, page: 1, size: 20 })
      return page.items.map((item) => ({ id: item.id, label: item.title }))
    },
    enabled: active && (type === 'CATEGORY' || Boolean(keyword)),
  })

  const isSearching = type !== 'CATEGORY' && Boolean(keyword)
  const options = (targets.data ?? [])
    .filter((item) => (type === 'CATEGORY' ? item.label.toLowerCase().includes(keyword.toLowerCase()) : true))
    .slice(0, 20)

  return (
    <div className="space-y-2">
      <div className="flex flex-col gap-2 sm:flex-row">
        <Select
          value={type}
          aria-label="Loại phạm vi"
          onChange={(event) => {
            setType(event.target.value as VoucherScopeType)
            setTerm('')
          }}
          className="h-10 rounded-xl sm:w-44"
        >
          <option value="CATEGORY">Danh mục</option>
          <option value="BOOK">Sách</option>
          <option value="AUTHOR">Tác giả</option>
        </Select>
        <div className="relative flex-1">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
          <Input
            value={term}
            onChange={(event) => setTerm(event.target.value)}
            placeholder={
              type === 'BOOK'
                ? 'Tìm theo tên sách…'
                : type === 'AUTHOR'
                  ? 'Tìm theo tên tác giả…'
                  : 'Lọc danh mục…'
            }
            className="h-10 rounded-xl pl-9"
          />
        </div>
      </div>

      {targets.isError && <p className="text-xs text-destructive">{errorMessage(targets.error)}</p>}

      {targets.isFetching && <p className="text-xs text-muted-foreground">Đang tải…</p>}

      {targets.data && options.length === 0 && !targets.isFetching && (
        <p className="text-xs text-muted-foreground">
          {isSearching ? 'Không tìm thấy kết quả.' : 'Chưa có danh mục nào để chọn.'}
        </p>
      )}

      {options.length > 0 && (
        <div className="max-h-40 space-y-1 overflow-y-auto rounded-lg border p-1">
          {options.map((item) => (
            <ScopeOption
              key={item.id}
              label={item.label}
              disabled={taken.has(`${type}:${item.id}`)}
              onAdd={() => onAdd({ type, targetId: item.id, name: item.label })}
            />
          ))}
        </div>
      )}
    </div>
  )
}

function ScopeOption({
  label,
  disabled,
  onAdd,
}: {
  label: string
  disabled: boolean
  onAdd: () => void
}) {
  return (
    <button
      type="button"
      disabled={disabled}
      onClick={onAdd}
      className={cn(
        'flex w-full items-center justify-between gap-2 rounded-md px-2 py-1.5 text-left text-xs transition-colors',
        disabled
          ? 'cursor-not-allowed text-muted-foreground/60'
          : 'hover:bg-primary/10 hover:text-primary cursor-pointer',
      )}
    >
      <span className="truncate font-medium">{label}</span>
      {!disabled && <Plus className="h-3.5 w-3.5 shrink-0" />}
    </button>
  )
}
