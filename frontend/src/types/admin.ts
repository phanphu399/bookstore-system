/** DTO admin dashboard — khớp backend admin module. */
import type { OrderResponse } from '@/types/commerce.ts'

export interface TopSeller {
  bookId?: string
  bookTitle: string
  unitsSold: number
  revenue: number
}

export interface LowStockBook {
  bookTitle: string
  quantity: number
  categoryName: string | null
}

export interface OrderStatusCount {
  status: 'PENDING' | 'CONFIRMED' | 'SHIPPING' | 'DELIVERED' | 'CANCELLED'
  count: number
  percent: number
}

export interface DashboardResponse {
  totalBooks: number
  totalOrders: number
  totalRevenue: number
  totalUsers: number
  lowStockCount: number
  failedSyncCount: number
  todayOrders: number
  revenueSeries: number[]
  revenueGrowthPercent: number | null
  userGrowthPercent: number | null
  recentOrders: OrderResponse[]
  topSellers?: TopSeller[]
  lowStockBooks?: LowStockBook[]
  orderStatusCounts?: OrderStatusCount[]
}

export interface NotificationResponse {
  pendingOrders: number
}
