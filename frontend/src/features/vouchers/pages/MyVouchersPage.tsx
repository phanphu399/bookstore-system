import { useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Copy, Gift, ShoppingBag, TicketPercent, Truck } from 'lucide-react'
import { vouchersApi } from '@/api/vouchers.ts'
import { errorMessage } from '@/api/client.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { formatCurrency } from '@/lib/format.ts'
import { cn } from '@/lib/utils.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { Badge } from '@/features/shared/ui/Badge.tsx'
import { Button } from '@/features/shared/ui/Button.tsx'
import { EmptyState } from '@/features/shared/ui/EmptyState.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { PageSpinner } from '@/features/shared/ui/Spinner.tsx'
import type {
  ClaimableVoucherResponse,
  UserVoucherResponse,
  UserVoucherStatus,
  VoucherType,
} from '@/types/voucher.ts'

type WalletTab = 'AVAILABLE' | 'USED' | 'EXPIRED'

const TAB_META: { key: WalletTab; label: string }[] = [
  { key: 'AVAILABLE', label: 'Đang dùng được' },
  { key: 'USED', label: 'Đã sử dụng' },
  { key: 'EXPIRED', label: 'Hết hạn' },
]

const STATUS_BADGE: Record<UserVoucherStatus, { label: string; variant: 'success' | 'info' | 'destructive' }> = {
  AVAILABLE: { label: 'Sẵn sàng dùng', variant: 'success' },
  USED: { label: 'Đã dùng', variant: 'info' },
  EXPIRED: { label: 'Hết hạn', variant: 'destructive' },
}

function stubHeadline(type: VoucherType, value: number, valueLabel: string): { main: string; sub: string } {
  if (type === 'FREE_SHIPPING') {
    return { main: '0 đ', sub: 'Phí vận chuyển' }
  }
  if (type === 'PERCENT') {
    return { main: `${Number(value)}%`, sub: 'Giảm đơn hàng' }
  }
  if (type === 'FIXED') {
    return {
      main: value >= 1000 ? `${Math.round(value / 1000)}k` : formatCurrency(value),
      sub: 'Giảm trực tiếp',
    }
  }
  if (type === 'TIERED') {
    return { main: 'Theo bậc', sub: 'Đơn càng lớn giảm sâu' }
  }
  return { main: valueLabel, sub: 'Ưu đãi đặc biệt' }
}

function validityText(daysLeft: number): string {
  if (daysLeft <= 0) return 'Hết hạn hôm nay'
  if (daysLeft === 1) return 'Còn 1 ngày'
  return `Còn ${daysLeft} ngày`
}

/** Trang Săn mã ưu đãi & Ví mã giảm giá cá nhân. */
export function MyVouchersPage() {
  const toast = useToast()
  const queryClient = useQueryClient()
  const [tab, setTab] = useState<WalletTab>('AVAILABLE')
  const [claimingId, setClaimingId] = useState<string | null>(null)

  const claimable = useQuery({
    queryKey: queryKeys.claimableVouchers,
    queryFn: vouchersApi.claimable,
  })

  const wallet = useQuery({
    queryKey: queryKeys.myVoucherWallet,
    queryFn: vouchersApi.wallet,
  })

  const count = useQuery({
    queryKey: queryKeys.myVoucherCount,
    queryFn: vouchersApi.walletCount,
  })

  const claimMutation = useMutation({
    mutationFn: (voucherId: string) => vouchersApi.claim(voucherId),
    onMutate: (voucherId) => {
      setClaimingId(voucherId)
    },
    onSuccess: (claimed) => {
      toast.success('Đã lưu mã vào ví', `Mã ${claimed.code} đã sẵn sàng để dùng ở bước thanh toán.`)
      queryClient.setQueryData<ClaimableVoucherResponse[]>(
        queryKeys.claimableVouchers,
        (prev) => prev?.filter((item) => item.id !== claimed.voucherId) ?? [],
      )
      void queryClient.invalidateQueries({ queryKey: queryKeys.claimableVouchers })
      void queryClient.invalidateQueries({ queryKey: queryKeys.myVoucherWallet })
      void queryClient.invalidateQueries({ queryKey: queryKeys.myVoucherCount })
      void queryClient.invalidateQueries({ queryKey: ['vouchers', 'my', 'usable'] })
    },
    onError: (err) => {
      toast.error('Không thể nhận mã', errorMessage(err))
      void queryClient.invalidateQueries({ queryKey: queryKeys.claimableVouchers })
    },
    onSettled: () => {
      setClaimingId(null)
    },
  })

  const grouped = useMemo(() => {
    const items = wallet.data ?? []
    return {
      AVAILABLE: items.filter((item) => item.status === 'AVAILABLE'),
      USED: items.filter((item) => item.status === 'USED'),
      EXPIRED: items.filter((item) => item.status === 'EXPIRED'),
    }
  }, [wallet.data])

  const tabs: { key: WalletTab; label: string; count: number }[] = TAB_META.map((meta) => ({
    ...meta,
    count: grouped[meta.key].length,
  }))

  const items = grouped[tab]
  const allClaimable = useMemo(() => claimable.data ?? [], [claimable.data])
  const openOffers = useMemo(
    () => allClaimable.filter((offer) => !offer.claimed),
    [allClaimable],
  )

  const copyCode = async (code: string) => {
    try {
      await navigator.clipboard.writeText(code)
      toast.success(`Đã sao chép mã ${code}`, 'Bạn có thể dán mã này ở bước thanh toán.')
    } catch {
      toast.error('Không sao chép được mã. Bạn có thể tự nhập tay mã này.')
    }
  }

  if (wallet.isLoading && claimable.isLoading) {
    return <PageSpinner label="Đang tải ưu đãi và ví mã…" />
  }

  if (wallet.isError) {
    return (
      <div className="mx-auto w-full max-w-5xl px-4 py-10">
        <ErrorState
          error={new Error(errorMessage(wallet.error))}
          onRetry={() => void wallet.refetch()}
        />
      </div>
    )
  }

  const availableCount = count.data?.available ?? grouped.AVAILABLE.length

  return (
    <div className="mx-auto w-full max-w-5xl space-y-10 px-4 py-8 sm:py-10">
      <header className="flex flex-wrap items-end justify-between gap-4 border-b border-border pb-6">
        <div className="space-y-1.5">
          <h1 className="flex items-center gap-2.5 text-2xl font-bold tracking-tight text-foreground sm:text-3xl">
            <TicketPercent className="h-7 w-7 text-indigo-600 dark:text-indigo-400" />
            Ví mã giảm giá
          </h1>
          <p className="max-w-xl text-sm text-muted-foreground">
            {availableCount > 0
              ? `Bạn đang có ${availableCount} mã sẵn sàng dùng. Mã trong ví sẽ được tự động xét áp khi đặt hàng.`
              : 'Nhận các mã ưu đãi đang mở bên dưới để tự động áp dụng khi thanh toán đơn sách.'}
          </p>
        </div>

        <Link to="/books">
          <Button variant="outline" size="sm" className="gap-2 rounded-xl">
            <ShoppingBag className="h-4 w-4" />
            Tiếp tục chọn sách
          </Button>
        </Link>
      </header>

      {/* Kho mã có thể săn / nhận vào ví */}
      <section aria-labelledby="claimable-heading" className="space-y-4">
        <div className="flex flex-wrap items-baseline justify-between gap-2">
          <div>
            <h2 id="claimable-heading" className="text-lg font-bold text-foreground">
              Mã ưu đãi đang mở
            </h2>
            <p className="text-xs text-muted-foreground">
              Bấm nhận một lần để lưu vào ví cá nhân trước khi hết lượt.
            </p>
          </div>
          {openOffers.length > 0 && (
            <span className="text-xs font-medium text-muted-foreground">
              {openOffers.length} chương trình
            </span>
          )}
        </div>

        {claimable.isError ? (
          <div className="rounded-2xl border border-dashed border-amber-500/40 bg-amber-500/5 px-5 py-4 text-xs text-amber-700 dark:text-amber-300">
            Chưa tải được danh sách mã đang mở ({errorMessage(claimable.error)}). Nếu bạn vừa cập nhật code, hãy khởi động lại Backend ở cổng 8081.
          </div>
        ) : openOffers.length === 0 ? (
          <div className="rounded-2xl border border-dashed border-border bg-card/50 px-5 py-5 text-xs text-muted-foreground">
            {allClaimable.length > 0
              ? 'Bạn đã lưu hết các mã ưu đãi đang mở — hãy kiểm tra ở mục Ví của tôi bên dưới.'
              : 'Hiện chưa có chiến dịch mã nhận vào ví nào đang mở. Admin có thể tạo mới ở trang Quản lý mã giảm giá và bật tùy chọn “Cho phép nhận vào ví”.'}
          </div>
        ) : (
          <ul className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {openOffers.map((offer) => (
              <ClaimableTicket
                key={offer.id}
                offer={offer}
                claiming={claimingId === offer.id}
                onClaim={() => claimMutation.mutate(offer.id)}
              />
            ))}
          </ul>
        )}
      </section>

      {/* Ví cá nhân */}
      <section aria-labelledby="wallet-heading" className="space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h2 id="wallet-heading" className="text-lg font-bold text-foreground">
            Ví của tôi
          </h2>

          <div className="flex flex-wrap gap-2" role="tablist" aria-label="Lọc mã trong ví">
            {tabs.map((item) => (
              <button
                key={item.key}
                type="button"
                role="tab"
                aria-selected={tab === item.key}
                onClick={() => setTab(item.key)}
                className={cn(
                  'cursor-pointer rounded-full border px-3.5 py-1.5 text-xs font-semibold transition-colors',
                  tab === item.key
                    ? 'border-indigo-600 bg-indigo-600 text-white dark:border-indigo-500 dark:bg-indigo-500'
                    : 'border-border bg-card text-muted-foreground hover:bg-muted/60 hover:text-foreground',
                )}
              >
                {item.label} ({item.count})
              </button>
            ))}
          </div>
        </div>

        {items.length === 0 ? (
          <EmptyState
            icon={Gift}
            title={tab === 'AVAILABLE' ? 'Ví của bạn chưa có mã nào dùng được' : 'Chưa có mã trong mục này'}
            description={
              tab === 'AVAILABLE'
                ? openOffers.length > 0
                  ? 'Hãy bấm "Nhận vào ví" ở mục Mã ưu đãi đang mở phía trên để lưu mã sử dụng.'
                  : 'Khi cửa hàng mở chiến dịch tặng mã mới, bạn có thể lưu vào ví ngay tại đây.'
                : undefined
            }
            action={
              <Link to="/books">
                <Button variant="outline" size="sm">
                  Khám phá sách
                </Button>
              </Link>
            }
          />
        ) : (
          <ul className="grid gap-4 sm:grid-cols-2">
            {items.map((item) => (
              <WalletTicket key={item.id} voucher={item} onCopy={copyCode} />
            ))}
          </ul>
        )}
      </section>
    </div>
  )
}

function TicketNotches({ compact = false }: { compact?: boolean }) {
  const size = compact
    ? '-top-[7px] -left-[7px] h-3.5 w-3.5'
    : '-top-2.5 -left-2.5 h-5 w-5'
  const bottomSize = compact
    ? '-bottom-[7px] -left-[7px] h-3.5 w-3.5'
    : '-bottom-2.5 -left-2.5 h-5 w-5'
  return (
    <>
      <span
        aria-hidden="true"
        className={cn('pointer-events-none absolute rounded-full border border-border bg-background', size)}
      />
      <span
        aria-hidden="true"
        className={cn('pointer-events-none absolute rounded-full border border-border bg-background', bottomSize)}
      />
    </>
  )
}

function ClaimableTicket({
  offer,
  claiming,
  onClaim,
}: {
  offer: ClaimableVoucherResponse
  claiming: boolean
  onClaim: () => void
}) {
  const { main, sub } = stubHeadline(offer.type, offer.value, offer.valueLabel)

  return (
    <li className="flex overflow-hidden rounded-xl border border-border bg-card transition-colors hover:border-foreground/25">
      {/* Cuống vé trái gọn */}
      <div className="flex w-20 shrink-0 flex-col justify-center bg-indigo-600 px-2 py-2.5 text-center text-white dark:bg-indigo-600/90 sm:w-24">
        <div className="flex justify-center pb-0.5">
          {offer.type === 'FREE_SHIPPING' ? (
            <Truck className="h-3.5 w-3.5 opacity-90" />
          ) : (
            <TicketPercent className="h-3.5 w-3.5 opacity-90" />
          )}
        </div>
        <span className="text-base font-extrabold tracking-tight tabular-nums leading-tight sm:text-lg">
          {main}
        </span>
        <span className="mt-0.5 text-[10px] font-medium leading-tight text-indigo-100">
          {sub}
        </span>
      </div>

      {/* Thân vé phải + đường rãnh xé */}
      <div className="relative flex min-w-0 flex-1 flex-col justify-between gap-2 border-l border-dashed border-border p-2.5 pl-3.5">
        <TicketNotches compact />

        <div className="space-y-1">
          <div className="flex items-start justify-between gap-1.5">
            <span className="truncate font-mono text-xs font-bold tracking-wide text-foreground">
              {offer.code}
            </span>
            <span
              className={cn(
                'shrink-0 text-[10px] font-medium',
                offer.daysLeft <= 2 ? 'text-amber-600 dark:text-amber-400' : 'text-muted-foreground',
              )}
            >
              {validityText(offer.daysLeft)}
            </span>
          </div>

          <p className="truncate text-[11px] font-medium text-foreground/90">{offer.valueLabel}</p>

          <p className="line-clamp-1 text-[11px] text-muted-foreground">
            {offer.minOrder > 0 ? `Đơn từ ${formatCurrency(offer.minOrder)}` : 'Không cần đơn tối thiểu'}
            {offer.firstOrderOnly ? ', chỉ đơn đầu' : ''}
          </p>
        </div>

        <div className="flex items-center justify-end">
          <Button
            size="sm"
            loading={claiming}
            onClick={onClaim}
            className="h-7 rounded-lg bg-indigo-600 px-2.5 text-[11px] font-semibold text-white hover:bg-indigo-700 dark:bg-indigo-500 dark:hover:bg-indigo-600"
          >
            Nhận vào ví
          </Button>
        </div>
      </div>
    </li>
  )
}

function WalletTicket({
  voucher,
  onCopy,
}: {
  voucher: UserVoucherResponse
  onCopy: (code: string) => void
}) {
  const badge = STATUS_BADGE[voucher.status]
  const usable = voucher.usable
  const { main, sub } = stubHeadline(voucher.type, voucher.value, voucher.valueLabel)

  return (
    <li
      className={cn(
        'flex overflow-hidden rounded-2xl border bg-card transition-colors',
        usable
          ? 'border-border hover:border-foreground/25'
          : 'border-border/70 opacity-75',
      )}
    >
      {/* Cuống vé trái */}
      <div
        className={cn(
          'flex w-28 shrink-0 flex-col justify-center px-3 py-4 text-center sm:w-32',
          usable
            ? 'bg-emerald-600 text-white dark:bg-emerald-700'
            : 'bg-muted text-muted-foreground',
        )}
      >
        <div className="flex justify-center pb-1">
          {voucher.type === 'FREE_SHIPPING' ? (
            <Truck className="h-4 w-4 opacity-90" />
          ) : (
            <TicketPercent className="h-4 w-4 opacity-90" />
          )}
        </div>
        <span className="text-xl font-extrabold tracking-tight tabular-nums leading-tight sm:text-2xl">
          {main}
        </span>
        <span
          className={cn(
            'mt-1 text-[11px] font-medium leading-tight',
            usable ? 'text-emerald-100' : 'text-muted-foreground',
          )}
        >
          {sub}
        </span>
      </div>

      {/* Thân vé phải */}
      <div className="relative flex min-w-0 flex-1 flex-col justify-between gap-3 border-l border-dashed border-border p-4 pl-5">
        <TicketNotches />

        <div className="space-y-1.5">
          <div className="flex items-start justify-between gap-2">
            <span className="font-mono text-sm font-bold tracking-wide text-foreground">
              {voucher.code}
            </span>
            <Badge variant={badge.variant}>{badge.label}</Badge>
          </div>

          <p className="text-xs font-medium text-foreground/90">{voucher.valueLabel}</p>

          <p className="text-xs text-muted-foreground">
            {voucher.minOrder > 0 ? `Đơn tối thiểu ${formatCurrency(voucher.minOrder)}` : 'Không yêu cầu đơn tối thiểu'}
            {usable ? ` — ${validityText(voucher.daysLeft).toLowerCase()}` : ''}
          </p>

          {voucher.note && <p className="text-xs text-amber-600 dark:text-amber-400">{voucher.note}</p>}
        </div>

        <div className="flex items-center justify-end gap-2 pt-1">
          {usable ? (
            <>
              <Button
                size="sm"
                variant="outline"
                onClick={() => onCopy(voucher.code)}
                className="gap-1.5 rounded-lg text-xs"
              >
                <Copy className="h-3.5 w-3.5" />
                Sao chép
              </Button>
              <Link to="/cart">
                <Button
                  size="sm"
                  className="rounded-lg bg-emerald-600 px-3.5 text-xs font-semibold text-white hover:bg-emerald-700 dark:bg-emerald-600 dark:hover:bg-emerald-500"
                >
                  Dùng ngay
                </Button>
              </Link>
            </>
          ) : (
            <span className="text-xs font-medium text-muted-foreground">
              {voucher.status === 'USED' ? 'Đã áp dụng cho đơn hàng' : 'Mã đã hết hạn sử dụng'}
            </span>
          )}
        </div>
      </div>
    </li>
  )
}
