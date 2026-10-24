import type { MemberLevel } from '@/types/auth.ts'

/** Nhãn + màu hạng thành viên — khớp enum MemberLevel phía backend (V59). */
export const MEMBER_LEVEL_META: Record<MemberLevel, { label: string; className: string }> = {
  BRONZE: { label: 'Hạng Đồng', className: 'bg-amber-500/15 text-amber-700 dark:text-amber-400' },
  SILVER: { label: 'Hạng Bạc', className: 'bg-slate-500/15 text-slate-600 dark:text-slate-300' },
  GOLD: { label: 'Hạng Vàng', className: 'bg-yellow-500/15 text-yellow-700 dark:text-yellow-400' },
  PLATINUM: { label: 'Hạng Kim cương', className: 'bg-cyan-500/15 text-cyan-700 dark:text-cyan-400' },
}