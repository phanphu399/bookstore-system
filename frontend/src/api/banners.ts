import { http } from '@/api/client.ts'
import { cleanParams } from '@/lib/params.ts'
import type { BannerResponse, BannerUpsertInput } from '@/types/banner.ts'

export const bannersApi = {
  /** Banner đang hiển thị (public) — truyền position để lọc HERO/SIDE/WIDE. */
  async list(position?: string): Promise<BannerResponse[]> {
    const { data } = await http.get<BannerResponse[]>('/banners', {
      params: cleanParams({ position }),
    })
    return data
  },

  /** Toàn bộ banner (admin) — kể cả tắt / ngoài khung thời gian. */
  async adminList(): Promise<BannerResponse[]> {
    const { data } = await http.get<BannerResponse[]>('/admin/banners')
    return data
  },

  async create(payload: BannerUpsertInput): Promise<BannerResponse> {
    const { data } = await http.post<BannerResponse>('/admin/banners', payload)
    return data
  },

  async update(id: string, payload: BannerUpsertInput): Promise<BannerResponse> {
    const { data } = await http.put<BannerResponse>(`/admin/banners/${id}`, payload)
    return data
  },

  async remove(id: string): Promise<void> {
    await http.delete(`/admin/banners/${id}`)
  },

  /** Sắp xếp lại thứ tự banner theo thứ tự id truyền vào (admin). */
  async reorder(ids: string[]): Promise<void> {
    await http.put('/admin/banners/reorder', ids)
  },

  /** Ghi nhận 1 lượt hiển thị banner (public, fire-and-forget — lỗi thì bỏ qua). */
  async recordView(id: string): Promise<void> {
    await http.post(`/banners/${id}/view`)
  },

  /** Ghi nhận 1 lượt bấm CTA banner (public, fire-and-forget). */
  async recordClick(id: string): Promise<void> {
    await http.post(`/banners/${id}/click`)
  },
}
