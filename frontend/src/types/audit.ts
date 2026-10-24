/**
 * DTO nhật ký hoạt động — khớp backend (com.bookstore.audit, /api/admin/audit-logs, V54).
 * Mỗi dòng là một HÀNH ĐỘNG có nghĩa (đăng nhập, sửa sách, đổi trạng thái đơn…) kèm
 * nhóm tài nguyên bị tác động, kết quả và mô tả tiếng Việt để admin đọc được ngay.
 */
export type AuditStatus = 'SUCCESS' | 'FAILED'

export type AuditResource =
  | 'AUTH'
  | 'BOOK'
  | 'ORDER'
  | 'USER'
  | 'CATALOG'
  | 'VOUCHER'
  | 'REVIEW'
  | 'ADDRESS'
  | 'AI'
  | 'SHOP'
  | 'ADMIN'
  | 'SYSTEM'

export type AuditAction =
  | 'REQUEST'
  | 'LOGIN_SUCCESS'
  | 'GOOGLE_LOGIN_SUCCESS'
  | 'LOGIN_FAILED'
  | 'LOGOUT'
  | 'TOKEN_REFRESHED'
  | 'REGISTERED'
  | 'EMAIL_VERIFICATION_SENT'
  | 'EMAIL_VERIFIED'
  | 'PASSWORD_RESET_REQUESTED'
  | 'PASSWORD_RESET_DONE'
  | 'PASSWORD_CHANGED'
  | 'PROFILE_UPDATED'
  | 'USER_CREATED_BY_ADMIN'
  | 'USER_UPDATED_BY_ADMIN'
  | 'USER_LOCKED'
  | 'USER_UNLOCKED'
  | 'USER_DELETED'
  | 'BOOK_CREATED'
  | 'BOOK_UPDATED'
  | 'BOOK_DELETED'
  | 'BOOK_STATUS_CHANGED'
  | 'BOOK_IMAGE_UPLOADED'
  | 'BOOK_REINDEXED'
  | 'ORDER_CREATED'
  | 'ORDER_STATUS_UPDATED'
  | 'ORDER_CANCELLED'
  | 'ORDER_INTERNAL_NOTE_ADDED'
  | 'CATALOG_CREATED'
  | 'CATALOG_UPDATED'
  | 'CATALOG_DELETED'
  | 'VOUCHER_CREATED'
  | 'VOUCHER_UPDATED'
  | 'VOUCHER_DELETED'
  | 'VOUCHER_BULK_APPLIED'
  | 'REVIEW_CREATED'
  | 'REVIEW_DELETED'
  | 'REVIEW_APPROVED'
  | 'REVIEW_REJECTED'
  | 'ADDRESS_CREATED'
  | 'ADDRESS_UPDATED'
  | 'ADDRESS_DELETED'
  | 'AI_CHAT'
  /** Mã của phiên bản cũ (trước V54) vẫn còn trong dữ liệu lịch sử. */
  | 'ACCESS'
  | 'ADMIN_ACTION'
  | 'LOGGED_IN'
  | 'LOGGED_OUT'

export interface AuditLogResponse {
  id: string
  userId: string | null
  email: string | null
  action: AuditAction
  resource: AuditResource | null
  status: AuditStatus | null
  /** Mô tả tiếng Việt đã diễn giải từ hành động, không còn là mã kỹ thuật. */
  description: string | null
  method: string | null
  path: string | null
  ip: string | null
  userAgent: string | null
  requestId: string | null
  metadata: string | null
  createdAt: string
  /** Gợi ý mở thẳng bản ghi gốc (đơn/sách/danh mục…) nếu service có ghi mã vào metadata. */
  targetType: string | null
  targetId: string | null
  /** Tên hành động đã dịch sẵn ở server, kèm ngữ cảnh nhóm tài nguyên. */
  actionLabel: string | null
  /** Tên trình duyệt và phiên bản lớn, ví dụ "Google Chrome 154". */
  browser: string | null
  /** Hệ điều hành, ví dụ "Windows 10/11", "iOS", "Android 10". */
  os: string | null
  /** Máy tính / Điện thoại / Máy tính bảng. */
  device: string | null
}

export interface AuditLogListQuery {
  query?: string
  action?: AuditAction | ''
  resource?: AuditResource | ''
  status?: AuditStatus | ''
  from?: string
  to?: string
  page: number
  size: number
}

/** Bộ lọc dùng chung cho bảng và nút xuất CSV (bỏ phân trang). */
export type AuditLogFilter = Omit<AuditLogListQuery, 'page' | 'size'>

/** Nhật ký của riêng một người dùng (hộp thoại trong modal hồ sơ ở trang Quản lý người dùng). */
export interface UserAuditLogQuery {
  userId: string
  action?: AuditAction | ''
  resource?: AuditResource | ''
  status?: AuditStatus | ''
  from?: string
  to?: string
  page: number
  size: number
}

export interface AuditSummaryResponse {
  total: number
  logins: number
  loginFailed: number
  logouts: number
  changes: number
  failures: number
  since: string
  topActions: { action: string; total: number }[]
  topResources: { resource: string; total: number }[]
}

/** Nhóm tài nguyên — dùng cho bộ lọc và badge cột "Khu vực". */
export const AUDIT_RESOURCES: { value: AuditResource; label: string }[] = [
  { value: 'AUTH', label: 'Tài khoản' },
  { value: 'BOOK', label: 'Sách' },
  { value: 'ORDER', label: 'Đơn hàng' },
  { value: 'USER', label: 'Người dùng' },
  { value: 'CATALOG', label: 'Danh mục' },
  { value: 'VOUCHER', label: 'Voucher' },
  { value: 'REVIEW', label: 'Đánh giá' },
  { value: 'ADDRESS', label: 'Địa chỉ' },
  { value: 'AI', label: 'Trợ lý AI' },
  { value: 'SHOP', label: 'Cửa hàng' },
  { value: 'ADMIN', label: 'Quản trị' },
  { value: 'SYSTEM', label: 'Hệ thống' },
]

export const AUDIT_STATUSES: { value: AuditStatus; label: string }[] = [
  { value: 'SUCCESS', label: 'Thành công' },
  { value: 'FAILED', label: 'Thất bại' },
]

/** Nhãn tiếng Việt của hành động; hành động lạ hiển thị nguyên mã để không mất thông tin. */
export const AUDIT_ACTIONS: { value: AuditAction; label: string }[] = [
  { value: 'REQUEST', label: 'Ghi tự động' },
  { value: 'LOGIN_SUCCESS', label: 'Đăng nhập' },
  { value: 'GOOGLE_LOGIN_SUCCESS', label: 'Đăng nhập bằng Google' },
  { value: 'LOGIN_FAILED', label: 'Đăng nhập thất bại' },
  { value: 'LOGOUT', label: 'Đăng xuất' },
  { value: 'TOKEN_REFRESHED', label: 'Làm mới phiên' },
  { value: 'REGISTERED', label: 'Đăng ký tài khoản' },
  { value: 'EMAIL_VERIFICATION_SENT', label: 'Gửi mã xác minh' },
  { value: 'EMAIL_VERIFIED', label: 'Xác minh email' },
  { value: 'PASSWORD_RESET_REQUESTED', label: 'Yêu cầu đặt lại mật khẩu' },
  { value: 'PASSWORD_RESET_DONE', label: 'Đặt lại mật khẩu' },
  { value: 'PASSWORD_CHANGED', label: 'Đổi mật khẩu' },
  { value: 'PROFILE_UPDATED', label: 'Cập nhật hồ sơ' },
  { value: 'USER_CREATED_BY_ADMIN', label: 'Tạo tài khoản (admin)' },
  { value: 'USER_UPDATED_BY_ADMIN', label: 'Cập nhật tài khoản (admin)' },
  { value: 'USER_LOCKED', label: 'Khoá tài khoản' },
  { value: 'USER_UNLOCKED', label: 'Mở khoá tài khoản' },
  { value: 'USER_DELETED', label: 'Xoá tài khoản' },
  { value: 'BOOK_CREATED', label: 'Thêm sách' },
  { value: 'BOOK_UPDATED', label: 'Sửa sách' },
  { value: 'BOOK_DELETED', label: 'Xoá sách' },
  { value: 'BOOK_STATUS_CHANGED', label: 'Đổi trạng thái sách' },
  { value: 'BOOK_IMAGE_UPLOADED', label: 'Đổi ảnh bìa sách' },
  { value: 'BOOK_REINDEXED', label: 'Đánh index lại sách' },
  { value: 'ORDER_CREATED', label: 'Tạo đơn hàng' },
  { value: 'ORDER_STATUS_UPDATED', label: 'Đổi trạng thái đơn' },
  { value: 'ORDER_CANCELLED', label: 'Huỷ đơn hàng' },
  { value: 'ORDER_INTERNAL_NOTE_ADDED', label: 'Thêm ghi chú đơn hàng' },
  { value: 'CATALOG_CREATED', label: 'Thêm danh mục/tác giả/NXB' },
  { value: 'CATALOG_UPDATED', label: 'Sửa danh mục/tác giả/NXB' },
  { value: 'CATALOG_DELETED', label: 'Xoá danh mục/tác giả/NXB' },
  { value: 'VOUCHER_CREATED', label: 'Tạo voucher' },
  { value: 'VOUCHER_UPDATED', label: 'Sửa voucher' },
  { value: 'VOUCHER_DELETED', label: 'Xoá voucher' },
  { value: 'VOUCHER_BULK_APPLIED', label: 'Thao tác voucher hàng loạt' },
  { value: 'REVIEW_CREATED', label: 'Viết đánh giá' },
  { value: 'REVIEW_DELETED', label: 'Xoá đánh giá' },
  { value: 'REVIEW_APPROVED', label: 'Duyệt đánh giá' },
  { value: 'REVIEW_REJECTED', label: 'Từ chối đánh giá' },
  { value: 'ADDRESS_CREATED', label: 'Thêm địa chỉ' },
  { value: 'ADDRESS_UPDATED', label: 'Sửa địa chỉ' },
  { value: 'ADDRESS_DELETED', label: 'Xoá địa chỉ' },
  { value: 'AI_CHAT', label: 'Hỏi trợ lý AI' },
  { value: 'ACCESS', label: 'Truy cập' },
  { value: 'ADMIN_ACTION', label: 'Thao tác quản trị' },
  { value: 'LOGGED_IN', label: 'Đăng nhập' },
  { value: 'LOGGED_OUT', label: 'Đăng xuất' },
]

export const AUDIT_ACTION_LABELS: Record<string, string> = AUDIT_ACTIONS.reduce<Record<string, string>>(
  (labels, item) => ({ ...labels, [item.value]: item.label }),
  {},
)

/**
 * Hành động do tầng ghi log tự sinh, không phải admin bấm.
 *
 * <p>Nhãn tiếng Việt của chúng chỉ lặp lại thứ đã có sẵn ở chỗ khác: "Truy cập
 * cửa hàng" thì cột nhóm tài nguyên đã ghi "Cửa hàng", còn "Ghi tự động" thì
 * `METHOD /path` đã nói rõ. Nên trong danh sách thì bỏ hẳn tiêu đề cho đỡ
 * lặp, còn ở popup chi tiết thì thay bằng `METHOD /path` — thứ admin tra
 * được chứ không phải câu chữ chung chung.
 */
export function isGenericAuditAction(action: string): boolean {
  return action === 'REQUEST' || action === 'ACCESS'
}

export const AUDIT_RESOURCE_LABELS: Record<string, string> = AUDIT_RESOURCES.reduce<Record<string, string>>(
  (labels, item) => ({ ...labels, [item.value]: item.label }),
  {},
)
