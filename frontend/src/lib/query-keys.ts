/** Query keys táº­p trung (docs 05 Â§5: TanStack Query). */
import type { AuditLogListQuery, UserAuditLogQuery } from '@/types/audit.ts'
import type { BookBrowseQuery, CatalogNameQuery } from '@/types/catalog.ts'
import type { OrderListQuery } from '@/types/commerce.ts'
import type { UserListQuery } from '@/types/auth.ts'
import type { PageParams } from '@/types/api.ts'
import type { ReportQueryRequest } from '@/types/report.ts'
import type { VoucherListQuery } from '@/types/voucher.ts'

export const queryKeys = {
  me: ['me'] as const,
  /**
   * Danh sÃ¡ch sÃ¡ch theo bá»™ lá»c â€” Báº®T BUá»˜C queryFn tráº£ vá» PageResponse
   * (items/page/totalElements). Trá»™n shape khÃ¡c (máº£ng, object lá»“ng) vÃ o cÃ¹ng
   * key sáº½ lÃ m trang danh má»¥c hiá»ƒu sai dá»¯ liá»‡u â†’ lÆ°á»›i trá»‘ng.
   */
  books: (params: BookBrowseQuery) => ['books', params] as const,
  bookSuggest: (term: string) => ['books', 'suggest', term] as const,
  book: (idOrSlug: string) => ['book', idOrSlug] as const,
  relatedBooks: (id: string) => ['book', id, 'related'] as const,
  categories: ['categories'] as const,
  banners: ['banners'] as const,
  authors: (params: CatalogNameQuery) => ['authors', params] as const,
  publishers: (params: CatalogNameQuery) => ['publishers', params] as const,
  cart: ['cart'] as const,
  shippingSettings: ['shipping', 'settings'] as const,
  /** Voucher ghim toÃ n site (flash sale + badge -X% trÃªn card). */
  featuredVouchers: ['vouchers', 'featured'] as const,
  claimableVouchers: ['vouchers', 'claimable'] as const,
  myVoucherWallet: ['vouchers', 'my', 'wallet'] as const,
  myVoucherCount: ['vouchers', 'my', 'wallet', 'count'] as const,
  /** Gá»£i Ã½ mÃ£ á»Ÿ checkout â€” khoÃ¡ theo tá»•ng Ä‘Æ¡n vÃ  phÃ­ ship vÃ¬ giÃ¡ trá»‹ giáº£m phá»¥ thuá»™c hai tham sá»‘ nÃ y. */
  myVoucherSuggestions: (subtotal: number, shippingFee: number) =>
    ['vouchers', 'my', 'usable', subtotal, shippingFee] as const,
  favorites: ['me', 'favorites'] as const,
  addresses: ['me', 'addresses'] as const,
  myOrders: (params: PageParams) => ['orders', 'me', params] as const,
  myOrder: (id: string) => ['orders', 'me', id] as const,
  /** Tra cứu đơn công khai bằng mã đơn — dùng lại được cả khi reload trang thành công. */
  trackedOrder: (orderNumber: string) => ['orders', 'track', orderNumber] as const,
  adminOrders: (params: OrderListQuery) => ['orders', 'admin', params] as const,
  adminOrder: (id: string) => ['orders', 'admin', id] as const,
  /** Ghi chÃº ná»™i bá»™ theo Ä‘Æ¡n â€” tÃ¡ch khá»i chi tiáº¿t Ä‘Æ¡n vÃ¬ Ä‘Æ°á»£c táº£i/lÃ m má»›i riÃªng. */
  adminOrderNotes: (id: string) => ['orders', 'admin', id, 'internal-notes'] as const,
  bookReviews: (bookId: string, params: PageParams) => ['reviews', 'book', bookId, params] as const,
  bookReviewSummary: (bookId: string) => ['reviews', 'book', bookId, 'summary'] as const,
  latestReviews: (limit: number) => ['reviews', 'latest', limit] as const,
  users: (params: UserListQuery) => ['users', params] as const,
  adminVouchers: (params: VoucherListQuery) => ['vouchers', 'admin', params] as const,
  adminVoucherOverview: ['vouchers', 'admin', 'overview'] as const,
  adminVoucherDetail: (id: string) => ['vouchers', 'admin', id, 'detail'] as const,
  adminVoucherUsages: (id: string, page: number) => ['vouchers', 'admin', id, 'usages', page] as const,
  adminVoucherStats: (id: string) => ['vouchers', 'admin', id, 'stats'] as const,
  adminVoucherSeries: (id: string, days: number) => ['vouchers', 'admin', id, 'series', days] as const,
  adminVoucherSegments: ['vouchers', 'admin', 'segments'] as const,
  adminVoucherShipping: ['vouchers', 'admin', 'shipping'] as const,
  auditLogs: (params: AuditLogListQuery) => ['audit', 'logs', params] as const,
  auditSummary: ['audit', 'summary'] as const,
  userAuditLogs: (params: UserAuditLogQuery) => ['audit', 'logs', 'user', params] as const,
  dashboard: ['admin', 'dashboard'] as const,
  reportCatalog: ['reports', 'catalog'] as const,
  reportQuery: (request: ReportQueryRequest) => ['reports', 'query', request] as const,
  notifications: ['admin', 'notifications'] as const,
  myNotifications: ['me', 'notifications'] as const,
  myNotificationsUnread: ['me', 'notifications', 'unread'] as const,
  emailTemplates: ['admin', 'email-templates'] as const,
  aiConversations: (params: PageParams) => ['ai', 'conversations', params] as const,
  aiConversation: (id: string) => ['ai', 'conversations', id] as const,
  aiOverview: ['ai', 'admin', 'overview'] as const,
  aiSettings: ['ai', 'admin', 'settings'] as const,
  aiVectorStats: ['ai', 'admin', 'vector-stats'] as const,
  adminAiConversations: (params: Record<string, unknown>) => ['ai', 'admin', 'conversations', params] as const,
  adminAiConversation: (id: string) => ['ai', 'admin', 'conversations', id] as const,
adminDocuments: (page: number) => ['documents', 'admin', page] as const,
  adminSystemDocuments: (page: number) => ['documents', 'system', 'admin', page] as const,
  // CMS
  siteSettings: ['cms', 'site-settings'] as const,
  homepageConfig: ['cms', 'homepage-config'] as const,
  checkoutConfig: ['public', 'checkout-config'] as const,
}

