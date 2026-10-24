import { http } from '@/api/client.ts'
import type { ShippingSettings } from '@/types/voucher.ts'

/** Cấu hình vận chuyển public — checkout cần biết phí ship trước khi đặt hàng. */
export const shippingApi = {
  async getSettings(): Promise<ShippingSettings> {
    const { data } = await http.get<ShippingSettings>('/shipping/settings')
    // Backend bỏ trường `freeShippingThreshold` khi chưa đặt ngưỡng (Jackson NON_NULL), nên chuẩn
    // hoá về `null` để phía dùng không phải xử lý cả `undefined`.
    return {
      enabled: data.enabled ?? false,
      flatFee: data.flatFee ?? 0,
      freeShippingThreshold: data.freeShippingThreshold ?? null,
      freeShippingEnabled: data.freeShippingEnabled ?? false,
    }
  },
}