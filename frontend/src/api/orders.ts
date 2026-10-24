import { http } from '@/api/client.ts'
import { cleanParams } from '@/lib/params.ts'
import type { PageResponse } from '@/types/api.ts'
import type {
  BuyNowRequest,
  CheckoutConfig,
  CheckoutRequest,
  GuestCheckoutRequest,
  OrderBatchStatusRequest,
  OrderBatchStatusResponse,
  OrderInternalNoteResponse,
  OrderListQuery,
  OrderResponse,
  OrderStatus,
  OrderStatusUpdateRequest,
  OrderSummaryResponse,
} from '@/types/commerce.ts'
import type { PageParams } from '@/types/api.ts'

/** Đặt hàng (docs/07 §3). */
export const ordersApi = {
  async checkout(payload: CheckoutRequest): Promise<OrderResponse> {
    const { data } = await http.post<OrderResponse>('/orders', payload)
    return data
  },
  async buyNow(payload: BuyNowRequest): Promise<OrderResponse> {
    const { data } = await http.post<OrderResponse>('/orders/buy-now', payload)
    return data
  },
  /** Đặt hàng không cần tài khoản — khách vãng lai điền thẳng thông tin + sản phẩm. */
  async guestCheckout(payload: GuestCheckoutRequest): Promise<OrderResponse> {
    const { data } = await http.post<OrderResponse>('/orders/guest', payload)
    return data
  },
  /** Cấu hình checkout công khai (Turnstile bật/tắt phía server) — dùng để chỉ render widget khi server xác minh. */
  async getCheckoutConfig(): Promise<CheckoutConfig> {
    const { data } = await http.get<CheckoutConfig>('/public/checkout-config')
    return data
  },
  /** Tra cứu đơn của khách vãng lai chỉ bằng mã đơn (mã đủ độ khó để không bị dò). */
  async track(orderNumber: string): Promise<OrderResponse> {
    const { data } = await http.get<OrderResponse>('/orders/track', {
      params: { orderNumber },
    })
    return data
  },
  async cancel(orderId: string): Promise<void> {
    await http.post(`/orders/${orderId}/cancel`)
  },
  async myOrders(params: PageParams = {}): Promise<PageResponse<OrderSummaryResponse>> {
    const { data } = await http.get<PageResponse<OrderSummaryResponse>>('/orders/me', {
      params: cleanParams(params),
    })
    return data
  },
  async myOrder(orderId: string): Promise<OrderResponse> {
    const { data } = await http.get<OrderResponse>(`/orders/me/${orderId}`)
    return data
  },
  async listAll(query: OrderListQuery = {}): Promise<PageResponse<OrderResponse>> {
    const { data } = await http.get<PageResponse<OrderResponse>>('/orders', {
      params: cleanParams(query),
    })
    return data
  },
  async adminDetail(orderId: string): Promise<OrderResponse> {
    const { data } = await http.get<OrderResponse>(`/orders/${orderId}`)
    return data
  },
  async updateStatus(orderId: string, status: OrderStatus): Promise<OrderResponse> {
    const payload: OrderStatusUpdateRequest = { status }
    const { data } = await http.patch<OrderResponse>(`/orders/${orderId}/status`, payload)
    return data
  },
  /** Một lần gọi cho cả lô — backend trả kết quả từng đơn kèm lý do bị bỏ qua. */
  async batchUpdateStatus(payload: OrderBatchStatusRequest): Promise<OrderBatchStatusResponse> {
    const { data } = await http.post<OrderBatchStatusResponse>('/orders/batch/status', payload)
    return data
  },
  async listInternalNotes(orderId: string): Promise<OrderInternalNoteResponse[]> {
    const { data } = await http.get<OrderInternalNoteResponse[]>(`/orders/${orderId}/internal-notes`)
    return data
  },
  async addInternalNote(orderId: string, content: string): Promise<OrderInternalNoteResponse> {
    const { data } = await http.post<OrderInternalNoteResponse>(
      `/orders/${orderId}/internal-notes`,
      { content },
    )
    return data
  },
  async deleteInternalNote(orderId: string, noteId: string): Promise<void> {
    await http.delete(`/orders/${orderId}/internal-notes/${noteId}`)
  },
}
