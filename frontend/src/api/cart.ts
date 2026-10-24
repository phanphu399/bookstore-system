import { http } from '@/api/client.ts'
import type {
  AddCartItemRequest,
  CartResponse,
  UpdateCartItemRequest,
} from '@/types/commerce.ts'

/** Giỏ hàng (docs/07 §3) — yêu cầu đăng nhập. */
export const cartApi = {
  async get(): Promise<CartResponse> {
    const { data } = await http.get<CartResponse>('/cart')
    return data
  },
  async add(payload: AddCartItemRequest): Promise<CartResponse> {
    const { data } = await http.post<CartResponse>('/cart/items', payload)
    return data
  },
  async update(itemId: string, payload: UpdateCartItemRequest): Promise<CartResponse> {
    const { data } = await http.patch<CartResponse>(`/cart/items/${itemId}`, payload)
    return data
  },
  async remove(itemId: string): Promise<void> {
    await http.delete(`/cart/items/${itemId}`)
  },
}
