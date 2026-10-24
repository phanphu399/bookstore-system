import { bannersApi } from '@/api/banners.ts'

/**
 * Ghi nhận hiệu quả hiển thị banner (V78) — public POST /api/banners/{id}/view
 * và /{id}/click. Fire-and-forget: lỗi tạm thời (offline/redeploy) được bỏ qua
 * nên việc theo dõi không bao giờ làm gián đoạn trang.
 */

/** Tập banner đã đếm lượt hiển thị trong phiên — tránh đếm lại khi carousel quay vòng. */
const viewedInSession = new Set<string>()

/** Ghi nhận 1 lượt hiển thị (1 banner/phiên/lần mở trang). */
export function trackBannerView(id: string | undefined | null): void {
  if (!id || viewedInSession.has(id)) return
  viewedInSession.add(id)
  void bannersApi.recordView(id).catch(() => undefined)
}

/** Ghi nhận 1 lượt bấm nút/link của banner. */
export function trackBannerClick(id: string | undefined | null): void {
  if (!id) return
  void bannersApi.recordClick(id).catch(() => undefined)
}