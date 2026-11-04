import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { TicketPercent } from 'lucide-react'
import { vouchersApi } from '@/api/vouchers.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { cn } from '@/lib/utils.ts'

/**
 * Nút ví mã trên header kèm badge số mã khách còn dùng được.
 *
 * <p>Đếm ở server (`GET /vouchers/wallet/count`) để khớp với điều kiện thật của mã; poll chậm vì
 * số lượng chỉ đổi khi khách nhận mã mới hoặc dùng mã ở checkout.
 */
export function VoucherWalletBadge() {
  const { data } = useQuery({
    queryKey: queryKeys.myVoucherCount,
    queryFn: vouchersApi.walletCount,
    staleTime: 60_000,
    refetchInterval: 5 * 60_000,
    retry: false,
  })

  const count = data?.available ?? 0

  return (
    <Link
      to="/vouchers"
      className="relative flex h-10 w-10 items-center justify-center rounded-full transition-colors hover:bg-muted/80"
      aria-label={`Ví mã giảm giá${count > 0 ? ` (${count} mã dùng được)` : ''}`}
      title="Ví mã giảm giá"
    >
      <TicketPercent className={cn('h-5 w-5 transition-colors', count > 0 && 'text-primary')} />
      {count > 0 && (
        <span className="absolute right-1.5 top-1.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-primary px-1 text-[10px] font-bold text-primary-foreground shadow-xs animate-in zoom-in">
          {count > 99 ? '99+' : count}
        </span>
      )}
    </Link>
  )
}
