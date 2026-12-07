/** DTO voucher — khớp backend (com.bookstore.voucher). */

export type VoucherType = 'PERCENT' | 'FIXED' | 'FREE_SHIPPING' | 'TIERED' | 'BUY_X_GET_Y'

/** Trạng thái suy ra ở thời điểm gọi API, không lưu trong DB. */
export type VoucherStatus = 'SCHEDULED' | 'ACTIVE' | 'PAUSED' | 'EXPIRED' | 'EXHAUSTED'

export type VoucherScopeType = 'CATEGORY' | 'BOOK' | 'AUTHOR'

export type UserVoucherStatus = 'AVAILABLE' | 'USED' | 'EXPIRED'

export type BulkVoucherAction = 'ACTIVATE' | 'DEACTIVATE' | 'EXTEND'

/** Một bậc của mã TIERED: "đơn từ minOrder trở lên giảm discount". */
export interface VoucherTier {
  minOrder: number
  discount: number
}

export interface VoucherValidationResponse {
  valid: boolean
  code: string | null
  discountAmount: number
  message: string
}

export interface VoucherResponse {
  id: string
  code: string
  type: VoucherType
  value: number
  minOrder: number
  maxDiscount: number | null
  startsAt: string
  expiresAt: string
  usageLimit: number | null
  usedCount: number
  active: boolean
  featured: boolean
  featuredLabel: string | null
  createdAt: string
  // --- V44+
  status: VoucherStatus
  perUserLimit: number
  maxDiscountPerUser: number | null
  budgetAmount: number | null
  spentAmount: number
  budgetRemaining: number | null
  usageRate: number | null
  tiers: VoucherTier[]
  buyXQuantity: number | null
  firstOrderOnly: boolean
  claimable: boolean
  stackable: boolean
  exclusive: boolean
  priority: number
  /** Số liệu bổ sung cho bảng admin, null khi không yêu cầu kèm thống kê. */
  distinctUsers: number | null
  claimCount: number | null
}

export interface VoucherScopeView {
  id: string
  type: VoucherScopeType
  targetId: string
  targetName: string
}

/** Số liệu hiệu quả chiến dịch — dùng chung cho detail.performance và endpoint /stats. */
export interface VoucherStats {
  usedCount: number
  distinctUsers: number
  claimCount: number
  orderCount: number
  totalDiscount: number
  avgDiscountPerUse: number
  budgetAmount: number | null
  spentAmount: number
  budgetRemaining: number | null
  /** % ngân sách đã tiêu, null nếu không đặt trước. */
  budgetBurnRate: number | null
  /** Lượt/ngày trung bình để admin dự phóng. */
  avgUsesPerDay: number
}

/** Chi tiết mã cho màn hình sửa: thông tin chung + phạm vi + hiệu quả. */
export interface VoucherDetailResponse {
  voucher: VoucherResponse
  scopes: VoucherScopeView[]
  performance: VoucherStats
}

export interface SetFeaturedRequest {
  featured: boolean
  featuredLabel?: string
}

export interface VoucherScopeRequest {
  type: VoucherScopeType
  targetId: string
}

/** Payload dùng chung cho tạo mới và sửa — backend chỉ có một DTO upsert. */
export interface VoucherUpsertRequest {
  code: string
  type: VoucherType
  value: number
  minOrder?: number
  maxDiscount?: number
  startsAt: string
  expiresAt: string
  usageLimit?: number | null
  active: boolean
  perUserLimit?: number
  maxDiscountPerUser?: number | null
  budgetAmount?: number | null
  tiers?: VoucherTier[]
  buyXQuantity?: number | null
  firstOrderOnly?: boolean
  claimable?: boolean
  stackable?: boolean
  exclusive?: boolean
  priority?: number
  scopes?: VoucherScopeRequest[]
}

export interface VoucherListQuery {
  query?: string
  type?: VoucherType | ''
  status?: VoucherStatus | ''
  active?: boolean | ''
  page: number
  size: number
}

export interface VoucherUsageResponse {
  id: string
  voucherId: string
  userId: string
  orderId: string | null
  discountAmount: number
  createdAt: string
}

export interface VoucherUsagePoint {
  date: string
  uses: number
  discount: number
}

export interface VoucherOverview {
  total: number
  active: number
  scheduled: number
  paused: number
  expired: number
  exhausted: number
  featured: number
  claimable: number
  totalDiscountGiven: number
  budgetTracked: number
  budgetTotal: number
  budgetRemaining: number
}

export interface BulkVoucherRequest {
  ids: string[]
  action: BulkVoucherAction
  days?: number
}

export interface BulkVoucherResult {
  requested: number
  succeeded: number
  /** Danh sách id không tồn tại (không phải mã bị bỏ qua vì lý do khác). */
  skipped: string[]
  message: string
}

export interface CloneVoucherRequest {
  code?: string
}

export interface VoucherScopeRef {
  type: VoucherScopeType
  targetId: string
}

/** Mã hiển thị công khai (flash sale trang chủ) — không lộ số liệu kinh doanh. */
export interface PublicVoucherResponse {
  id: string
  code: string
  type: VoucherType
  value: number
  minOrder: number
  maxDiscount: number | null
  valueLabel: string
  /** Bậc giảm TIERED (null với loại khác) — cho gợi ý "mua thêm X để giảm Y". */
  tiers: Array<{ minOrder: number; discount: number }> | null
  startsAt: string
  expiresAt: string
  featuredLabel: string | null
  daysLeft: number
  claimable?: boolean
  firstOrderOnly?: boolean
  scopes?: VoucherScopeRef[]
}

/** Mã giảm giá cho phép khách nhận vào ví (mục săn mã). */
export interface ClaimableVoucherResponse {
  id: string
  code: string
  type: VoucherType
  value: number
  minOrder: number
  maxDiscount: number | null
  valueLabel: string
  tiers: Array<{ minOrder: number; discount: number }> | null
  startsAt: string
  expiresAt: string
  daysLeft: number
  firstOrderOnly: boolean
  claimed: boolean
  walletStatus: UserVoucherStatus | null
}

/** Một lượt mã trong ví khách hàng. */
export interface UserVoucherResponse {
  id: string
  voucherId: string
  code: string
  type: VoucherType
  valueLabel: string
  value: number
  minOrder: number
  status: UserVoucherStatus
  claimedAt: string
  expiresAt: string
  usedAt: string | null
  orderId: string | null
  daysLeft: number
  usable: boolean
  note: string | null
}

/** Badge số mã trên header — backend trả cả ba nhóm để hiển thị tab ví. */
export interface VoucherWalletCount {
  available: number
  used: number
  expired: number
}

export interface SegmentSummary {
  id: string
  name: string
  description: string | null
  color: string | null
  buildMode: string | null
  memberCount: number
}

export interface SegmentRequest {
  name: string
  description?: string
  color?: string
}

export interface ShippingSettings {
  enabled: boolean
  flatFee: number
  freeShippingThreshold: number | null
  freeShippingEnabled: boolean
}

export interface ShippingSettingsRequest {
  enabled: boolean
  flatFee: number
  freeShippingThreshold?: number | null
}