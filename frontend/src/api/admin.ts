import { http } from '@/api/client.ts'
import type { DashboardResponse, NotificationResponse } from '@/types/admin.ts'
import type { PageResponse } from '@/types/api.ts'
import type { BookDetailResponse, BookListResponse } from '@/types/catalog.ts'

export interface AdminBookListQuery {
  q?: string
  categoryId?: string
  level?: 'BEGINNER' | 'INTERMEDIATE' | 'ADVANCED' | 'ALL_LEVELS'
  stock?: 'all' | 'in' | 'out' | 'low'
  status?: 'all' | 'active' | 'inactive'
  syncStatus?: 'COMPLETED' | 'PENDING' | 'FAILED'
  sort?: 'newest' | 'oldest' | 'units_desc' | 'units_asc' | 'revenue_desc' | 'revenue_asc' | 'stock_desc' | 'stock_asc' | 'price_desc' | 'price_asc' | 'title' | 'rating_desc'
  page?: number
  size?: number
}

/**
 * Dòng sách trong danh sách quản trị.
 *
 * `Omit<..., 'soldCount'>` là cố ý: endpoint admin trả `unitsSold` (tổng hợp từ
 * `order_items` của các đơn không huỷ) thay vì `soldCount` của storefront. Nếu kế thừa
 * nguyên `BookListResponse` thì type sẽ hứa một field mà API không bao giờ trả về.
 */
export interface AdminBookListItem extends Omit<BookListResponse, 'soldCount'> {
  isbn: string | null
  active: boolean
  syncStatus: 'COMPLETED' | 'PENDING' | 'FAILED' | null
  unitsSold: number
  revenue: number
  orderCount: number
  lastSoldAt: string | null
  updatedAt: string
}

export interface AdminBookSalesMonthly {
  month: string
  unitsSold: number
  revenue: number
}

export interface AdminBookSalesSoldLine {
  orderId: string
  orderNumber: string
  status: 'PENDING' | 'CONFIRMED' | 'SHIPPING' | 'DELIVERED' | 'CANCELLED'
  quantity: number
  unitPrice: number
  subtotal: number
  customerName: string | null
  soldAt: string
}

export interface AdminBookSalesResponse {
  bookId: string
  title: string
  isbn: string
  active: boolean
  syncStatus: 'COMPLETED' | 'PENDING' | 'FAILED' | null
  quantity: number
  unitsSold: number
  revenue: number
  orderCount: number
  cancelledOrderCount: number
  inventoryValue: number
  ratingAvg: number
  ratingCount: number
  lastSoldAt: string | null
  createdAt: string
  monthly: AdminBookSalesMonthly[]
  recentSales: AdminBookSalesSoldLine[]
}

export interface StockSummary {
  outOfStock: number
  lowStock: number
  inventoryValue: number
}

export const adminApi = {
  async dashboard(): Promise<DashboardResponse> {
    const { data } = await http.get<DashboardResponse>('/admin/dashboard')
    return data
  },

  async notifications(): Promise<NotificationResponse> {
    const { data } = await http.get<NotificationResponse>('/admin/notifications')
    return data
  },

  async books(query: AdminBookListQuery = {}): Promise<PageResponse<AdminBookListItem>> {
    const params: Record<string, string | number> = {}
    if (query.q) params.q = query.q
    if (query.categoryId) params.categoryId = query.categoryId
    if (query.level) params.level = query.level
    if (query.stock) params.stock = query.stock
    if (query.status) params.status = query.status
    if (query.syncStatus) params.syncStatus = query.syncStatus
    if (query.sort) params.sort = query.sort
    if (query.page) params.page = query.page
    if (query.size) params.size = query.size
    const { data } = await http.get<PageResponse<AdminBookListItem>>('/admin/books', { params })
    return data
  },

  async bookStockSummary(): Promise<StockSummary> {
    const { data } = await http.get<StockSummary>('/admin/books/stock-summary')
    return data
  },

  async bookSales(id: string): Promise<AdminBookSalesResponse> {
    const { data } = await http.get<AdminBookSalesResponse>(`/admin/books/${id}/sales`)
    return data
  },

  /**
   * Chi tiết sách cho form quản trị. Khác `booksApi.detail` ở chỗ endpoint public
   * chỉ trả sách `active` nên sách đang ẩn sẽ 404, không mở form sửa được.
   */
  async bookDetail(id: string): Promise<BookDetailResponse> {
    const { data } = await http.get<BookDetailResponse>(`/admin/books/${encodeURIComponent(id)}`)
    return data
  },
}
