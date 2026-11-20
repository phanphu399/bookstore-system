import { useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { ArrowRight, Copy, Gift, TicketPercent, Truck } from 'lucide-react'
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
import type { UserVoucherResponse, UserVoucherStatus } from '@/types/voucher.ts'

type WalletTab = 'AVAILABLE' | 'USED' | 'EXPIRED'

const TAB_META: { key: WalletTab; label: string }[] = [
  { key: 'AVAILABLE', label: 'Đang dùng được' },
  { key: 'USED', label: 'Đã sử dụng' },
  { key: 'EXPIRED', label: 'Hết hạn' },
]

const STATUS_BADGE: Record<UserVoucherStatus, { label: string; variant: 'success' | 'info' | 'destructive' }> = {
  AVAILABLE: { label: 'Còn hiệu lực', variant: 'success' },
  USED: { label: 'Đã dùng', variant: 'info' },
  EXPIRED: { label: 'Hết hạn', variant: 'destructive' },
}

/** Ví mã của tôi — khách xem, sao chép mã và theo dõi số mã còn dùng được. */
export function MyVouchersPage() {
  const toast = useToast()
  const [tab, setTab] = useState<WalletTab>('AVAILABLE')

  const wallet = useQuery({
    queryKey: queryKeys.myVoucherWallet,
    queryFn: vouchersApi.wallet,
  })

  const count = useQuery({
    queryKey: queryKeys.myVoucherCount,
    queryFn: vouchersApi.walletCount,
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

  const copyCode = async (code: string) => {
    try {
      await navigator.clipboard.writeText(code)
      toast.success(`Đã sao chép mã ${code}`, 'Dán vào ô mã giảm giá ở trang thanh toán.')
    } catch {
      toast.error('Không sao chép được mã. Bạn có thể tự nhập tay mã này.')
    }
  }

  if (wallet.isLoading) {
    return <PageSpinner label="Đang tải ví mã…" />
  }

  if (wallet.isError) {
    return (
      <div className="mx-auto w-full max-w-4xl px-4 py-10">
        <ErrorState
          error={new Error(errorMessage(wallet.error))}
          onRetry={() => void wallet.refetch()}
        />
      </div>
    )
  }

  return (
    <div className="mx-auto w-full max-w-4xl space-y-6 px-4 py-8 sm:py-10">
      <header className="space-y-2">
        <h1 className="flex items-center gap-2 text-2xl font-black tracking-tight text-foreground">
          <TicketPercent className="h-6 w-6 text-primary" /> Ví mã của tôi
        </h1>
        <p className="text-sm text-muted-foreground">
          {count.data && count.data.available > 0
            ? `Bạn đang có ${count.data.available} mã dùng được. Sao chép mã để áp dụng ở bước thanh toán.`
            : 'Săn mã ở các chương trình để nhận thêm ưu đãi.'}
        </p>
      </header>

      <div className="flex flex-wrap gap-2">
        {tabs.map((item) => (
          <button
            key={item.key}
            type="button"
            onClick={() => setTab(item.key)}
            aria-pressed={tab === item.key}
            className={cn(
              'cursor-pointer rounded-full border px-3.5 py-1.5 text-xs font-semibold transition-colors',
              tab === item.key
                ? 'border-primary bg-primary text-primary-foreground'
                : 'border-border text-muted-foreground hover:bg-muted/60 hover:text-foreground',
            )}
          >
            {item.label} ({item.count})
          </button>
        ))}
      </div>

      {items.length === 0 ? (
        <EmptyState
          icon={Gift}
          title={tab === 'AVAILABLE' ? 'Chưa có mã nào dùng được' : 'Danh sách trống'}
          description={
            tab === 'AVAILABLE'
              ? 'Hãy theo dõi các chương trình flash sale để nhận mã miễn phí vận chuyển hoặc giảm giá.'
              : undefined
          }
          action={
            <Link to="/books">
              <Button variant="outline" size="sm">
                Khám phá sách <ArrowRight className="h-3.5 w-3.5" />
              </Button>
            </Link>
          }
        />
      ) : (
        <ul className="grid gap-3 sm:grid-cols-2">
          {items.map((item) => (
            <WalletCard key={item.id} voucher={item} onCopy={copyCode} />
          ))}
        </ul>
      )}
    </div>
  )
}

function WalletCard({
  voucher,
  onCopy,
}: {
  voucher: UserVoucherResponse
  onCopy: (code: string) => void
}) {
  const badge = STATUS_BADGE[voucher.status]
  const disabled = !voucher.usable

  return (
    <li
      className={cn(
        'flex flex-col gap-3 rounded-2xl border border-dashed p-4 transition-colors',
        disabled
          ? 'border-border/70 bg-muted/20 opacity-70'
          : 'border-primary/40 bg-card hover:border-primary/70',
      )}
    >
      <div className="flex items-start justify-between gap-2">
        <div className="min-w-0">
          <p className="font-mono text-base font-black tracking-wide text-foreground">{voucher.code}</p>
          <p className="mt-0.5 flex items-center gap-1 text-xs font-semibold text-primary">
            {voucher.type === 'FREE_SHIPPING' && <Truck className="h-3 w-3" />}
            {voucher.valueLabel}
          </p>
        </div>
        <Badge variant={badge.variant}>{badge.label}</Badge>
      </div>

      {voucher.note && <p className="text-xs text-muted-foreground">{voucher.note}</p>}

      <dl className="grid grid-cols-2 gap-x-3 gap-y-1 text-[11px] text-muted-foreground">
        <div className="flex justify-between gap-2">
          <dt>Đơn tối thiểu</dt>
          <dd className="font-semibold text-foreground">{formatCurrency(voucher.minOrder)}</dd>
        </div>
        <div className="flex justify-between gap-2">
          <dt>Hạn dùng</dt>
          <dd className="font-semibold text-foreground">
            {voucher.daysLeft > 0 ? `${voucher.daysLeft} ngày` : 'Đã hết hạn'}
          </dd>
        </div>
      </dl>

      <div className="mt-auto">
        {voucher.usable ? (
          <Button size="sm" variant="outline" className="w-full" onClick={() => onCopy(voucher.code)}>
            <Copy className="h-3.5 w-3.5" /> Sao chép mã
          </Button>
        ) : (
          <p className="text-center text-[11px] font-medium text-muted-foreground">
            {voucher.status === 'USED' ? 'Mã đã được sử dụng' : 'Mã không còn hiệu lực'}
          </p>
        )}
      </div>
    </li>
  )
}
