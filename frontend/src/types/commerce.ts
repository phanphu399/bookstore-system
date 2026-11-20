/** DTO cart/order/review — khớp backend (docs/07 §5, §6, §8). */
import type { PageParams } from '@/types/api.ts'

// ------------------------------------------------------------------ Cart

export interface CartItemResponse {
  cartItemId: string
  bookId: string
  title: string
  slug: string
  imageUrl: string | null
  price: number
  quantity: number
  subtotal: number
  inStock: boolean
}

export interface CartResponse {
  id: string
  totalItems: number
  totalAmount: number
  updatedAt: string
  items: CartItemResponse[]
}

export interface AddCartItemRequest {
  bookId: string
  quantity: number
}

export interface UpdateCartItemRequest {
  quantity: number
}

// ------------------------------------------------------------------ Order

export type PaymentMethod = 'BANK_TRANSFER' | 'COD'

export type OrderStatus =
  | 'PENDING'
  | 'CONFIRMED'
  | 'SHIPPING'
  | 'DELIVERED'
  | 'CANCELLED'

export const ORDER_STATUSES: OrderStatus[] = [
  'PENDING',
  'CONFIRMED',
  'SHIPPING',
  'DELIVERED',
  'CANCELLED',
]

export interface OrderItemResponse {
  bookId: string | null
  bookTitle: string
  imageUrl?: string | null
  unitPrice: number
  quantity: number
  subtotal: number
}

export interface OrderItemSummary {
  bookId: string | null
  title: string
  imageUrl: string | null
  unitPrice: number
  quantity: number
}

export interface OrderResponse {
  id: string
  orderNumber: string
  status: OrderStatus
  paymentMethod: PaymentMethod
  shippingName: string
  shippingPhone: string
  shippingAddress: string
  note: string | null
  /** Tiền hàng trước giảm. */
  subtotal: number
  /** Phí vận chuyển dự kiến lúc đặt hàng. */
  shippingFee: number
  /** Phần phí vận chuyển được mã miễn phí ship trừ (V50). */
  shippingDiscount: number
  /** Tổng chiết khấu (cả phần trừ hàng lẫn phí ship). */
  discountAmount: number
  totalAmount: number
  voucherCode: string | null
  createdAt: string
  items: OrderItemResponse[]
}

export interface OrderSummaryResponse {
  id: string
  orderNumber: string
  status: OrderStatus
  totalAmount: number
  itemCount: number
  createdAt: string
  items?: OrderItemSummary[]
}

export interface CheckoutRequest {
  shippingName: string
  shippingPhone: string
  shippingAddress: string
  paymentMethod: PaymentMethod
  note?: string
  voucherCode?: string
  /** Khoá chống trùng — giữ qua reload để retry không tạo đơn mới. */
  idempotencyKey?: string
}

export interface BuyNowRequest extends CheckoutRequest {
  bookId: string
  quantity: number
}

/** Đặt hàng cho khách vãng lai — không giỏ, không tài khoản (V60). */
export interface GuestCheckoutRequest {
  shippingName: string
  shippingPhone: string
  shippingAddress: string
  /** Email tuỳ chọn — nếu có, khách nhận thư xác nhận đơn. */
  email?: string
  paymentMethod: PaymentMethod
  note?: string
  voucherCode?: string
  items: Array<{ bookId: string; quantity: number }>
  /** Khoá chống trùng (UUID sinh 1 lần khi mở form) — gửi lặp trả lại đơn cũ. */
  idempotencyKey?: string
  /** Honeypot: ô ẩn, người thật luôn để trống. */
  website?: string
  /** Thời điểm form được mở (epoch millis). */
  formOpenedAt?: number
  /** Token Cloudflare Turnstile khi tính năng chống bot được bật. */
  turnstileToken?: string
}

/** Cấu hình checkout công khai từ server (chỉ cờ bật/tắt, không lộ secret). */
export interface CheckoutConfig {
  /** Server có thực sự xác minh token Turnstile hay không. */
  turnstileEnabled: boolean
}

export interface OrderStatusUpdateRequest {
  status: OrderStatus
}

/** Đổi trạng thái nhiều đơn cùng lúc (admin). */
export interface OrderBatchStatusRequest {
  ids: string[]
  status: OrderStatus
}

/** Kết quả của từng đơn trong lô đổi trạng thái. */
export interface OrderBatchItem {
  orderId: string
  orderNumber: string | null
  fromStatus: string | null
  toStatus: string
  updated: boolean
  reason: string | null
}

export interface OrderBatchStatusResponse {
  requested: number
  succeeded: number
  failed: number
  items: OrderBatchItem[]
  message: string
}

/** Ghi chú nội bộ của nhân viên — chỉ admin thấy. */
export interface OrderInternalNoteResponse {
  id: string
  orderId: string
  authorEmail: string | null
  content: string
  createdAt: string
}

export interface OrderListQuery extends PageParams {
  userId?: string
  query?: string
  status?: OrderStatus | ''
}

/** Chuyển trạng thái hợp lệ phía UI (khớp state machine backend). */
export const ORDER_TRANSITIONS: Record<OrderStatus, OrderStatus[]> = {
  PENDING: ['CONFIRMED', 'CANCELLED'],
  CONFIRMED: ['SHIPPING', 'CANCELLED'],
  SHIPPING: ['DELIVERED'],
  DELIVERED: [],
  CANCELLED: [],
}

// ------------------------------------------------------------------ Review

export type ReviewStatus = 'PENDING' | 'APPROVED' | 'REJECTED'

export interface ReviewResponse {
  id: string
  bookId: string
  bookTitle: string
  userId: string
  userName: string
  rating: number
  title: string | null
  content: string | null
  status: ReviewStatus
  createdAt: string
  helpfulCount: number
  helpful: boolean
}

/** Tổng hợp điểm + histogram 1–5 sao (nút lọc đánh giá theo số sao). */
export interface ReviewSummaryResponse {
  avgRating: number
  ratingCount: number
  distribution: Record<number, number>
}

/** Kết quả bình chọn "Hữu ích" (toggle). */
export interface ReviewHelpfulResponse {
  reviewId: string
  helpfulCount: number
  helpful: boolean
}

export interface ReviewRequest {
  rating: number
  title?: string
  content?: string
}
