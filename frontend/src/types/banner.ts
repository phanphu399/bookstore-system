/** Banner trang chủ (migration V61) — dữ liệu công khai từ GET /api/banners. */
export type BannerPosition = 'HERO' | 'SIDE' | 'WIDE'
export type BannerLayout = 'SPLIT' | 'CENTER' | 'IMAGE'

export interface BannerResponse {
  id: string
  position: BannerPosition
  eyebrow: string | null
  title: string
  description: string | null
  ctaLabel: string | null
  ctaHref: string | null
  /** Tên màu admin chọn (indigo/blue/rose/... ) — ánh xạ sang class nền ở frontend. */
  tone: string
  layout: BannerLayout
  imageUrl: string | null
  videoUrl: string | null
  isVideoMuted: boolean
  sortOrder: number
  active: boolean
  startsAt: string | null
  endsAt: string | null
  /** Tổng lượt hiển thị (V78) — tăng qua public POST /api/banners/{id}/view. */
  viewCount: number
  /** Tổng lượt bấm CTA (V78) — tăng qua public POST /api/banners/{id}/click. */
  clickCount: number
}

/** Payload tạo/sửa banner (admin) — khớp BannerUpsertRequest phía backend. */
export interface BannerUpsertInput {
  title: string
  eyebrow?: string | null
  description?: string | null
  ctaLabel?: string | null
  ctaHref?: string | null
  position: BannerPosition | string
  tone?: string | null
  layout?: BannerLayout | string
  imageUrl?: string | null
  videoUrl?: string | null
  isVideoMuted?: boolean
  sortOrder?: number
  active?: boolean
  startsAt?: string | null
  endsAt?: string | null
}
