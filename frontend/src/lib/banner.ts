import type { BannerLayout, BannerResponse } from '@/types/banner.ts'

/**
 * Bảng màu banner phong cách hiện đại (tối, trầm, chuyển màu mượt) — thay cho
 * các dải màu bão hoà cũ. Nền gradient + ánh sáng nhẹ phía trên cho chiều sâu.
 */
export const BANNER_TONE_BG: Record<string, string> = {
  indigo: 'bg-[linear-gradient(135deg,#1e1b4b_0%,#3730a3_55%,#4f46e5_100%)]',
  blue: 'bg-[linear-gradient(135deg,#0c1f44_0%,#153e75_55%,#1d4ed8_100%)]',
  rose: 'bg-[linear-gradient(135deg,#4c0519_0%,#881337_55%,#be123c_100%)]',
  slate: 'bg-[linear-gradient(135deg,#0f172a_0%,#1e293b_55%,#334155_100%)]',
  emerald: 'bg-[linear-gradient(135deg,#022c22_0%,#065f46_55%,#0f766e_100%)]',
  amber: 'bg-[linear-gradient(135deg,#291607_0%,#7c2d12_55%,#d97706_100%)]',
  violet: 'bg-[linear-gradient(135deg,#2e1065_0%,#4c1d95_55%,#6d28d9_100%)]',
  cyan: 'bg-[linear-gradient(135deg,#082f3b_0%,#155e75_55%,#0e7490_100%)]',
}

/** Chiếu sáng mềm (góc trên-trái) tạo chiều sâu cho nền gradient màu. */
export const BANNER_GLOW =
  'bg-[radial-gradient(130%_130%_at_12%_0%,rgba(255,255,255,0.18),rgba(255,255,255,0)_55%)]'

/** Lớp phủ tối chung khi banner dùng ảnh làm nền — chữ luôn đọc rõ trên mọi ảnh. */
export const BANNER_SCRIM_BASE = 'bg-slate-950/45'

/** Phủ tối lệch trái (chữ căn trái). */
export const BANNER_SCRIM_LEFT =
  'bg-gradient-to-r from-slate-950/85 via-slate-950/45 to-slate-950/10'

/** Phủ tối đều (chữ căn giữa). */
export const BANNER_SCRIM_CENTER =
  'bg-gradient-to-t from-slate-950/80 via-slate-950/55 to-slate-950/45'

/** Phủ tối từ đáy lên (thẻ SIDE dọc — chữ ở đáy). */
export const BANNER_SCRIM_BOTTOM =
  'bg-gradient-to-t from-slate-950/90 via-slate-950/55 to-slate-950/10'

export function bannerToneBg(tone: string | null | undefined): string {
  return (tone && BANNER_TONE_BG[tone]) || BANNER_TONE_BG.slate
}

export function bannerLayoutOf(banner: BannerResponse): BannerLayout {
  return banner.layout === 'CENTER' || banner.layout === 'IMAGE' ? banner.layout : 'SPLIT'
}

/** CTA trỏ ra ngoài (http/https) thì mở tab mới, còn lại là link nội bộ. */
export function isExternalHref(href: string | null | undefined): boolean {
  return !!href && /^https?:\/\//i.test(href)
}

/** Nhãn tiếng Việt cho các vị trí banner (admin + gợi ý) — kèm số lượng hiển thị. */
export const BANNER_POSITION_LABELS: Record<string, string> = {
  HERO: 'Hero đầu trang (carousel)',
  SIDE: 'Card bên phải hero (tối đa 2)',
  WIDE: 'Banner ngang giữa trang (tối đa 4)',
}

/** Nhãn preset màu — khớp TONES của BannerService và khoá ở BANNER_TONE_BG. */
export const BANNER_TONE_LABELS: Record<string, string> = {
  indigo: 'Chàm sâu',
  blue: 'Xanh navy',
  rose: 'Rượu vang',
  slate: 'Than chì',
  emerald: 'Rêu rừng',
  amber: 'Hổ phách',
  violet: 'Tím than',
  cyan: 'Xanh mực',
}

/** Nhãn bố cục banner — storefront hiển thị đúng các bố cục này (chữ luôn nổi trên ảnh). */
export const BANNER_LAYOUT_LABELS: Record<string, string> = {
  SPLIT: 'Chữ bên trái',
  CENTER: 'Chữ căn giữa',
  IMAGE: 'Ảnh nền phủ tối, chữ nổi trên ảnh',
}
