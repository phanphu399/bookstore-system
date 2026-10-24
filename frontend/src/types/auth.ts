/** DTO auth/user — khớp backend user module (docs/07 §4, §9). */

export type UserStatus = 'ACTIVE' | 'LOCKED'

/** Hạng thành viên theo tổng chi tiêu các đơn DELIVERED (V59). */
export type MemberLevel = 'BRONZE' | 'SILVER' | 'GOLD' | 'PLATINUM'

export interface UserResponse {
  id: string
  email: string
  fullName: string
  phone: string | null
  avatarUrl: string | null
  status: UserStatus
  /** Email đã được xác thực chưa (login bị chặn tới khi true). */
  emailVerified: boolean
  roles: string[]
  preferredCategories?: string[]
  interestedSkills?: string[]
  readingLevel?: string | null
  bio?: string | null
  /** Lý do khoá/vô hiệu hoá tài khoản (chỉ có khi status = LOCKED). */
  lockReason?: string | null
  /** Lần hoạt động gần nhất (presence realtime) — online nếu trong ~2 phút. */
  lastActiveAt?: string | null
  /** Hạng thành viên hiện tại + tổng chi tiêu tích luỹ (V59). */
  memberLevel?: MemberLevel
  totalSpent?: number
  /** Hạng kế tiếp và ngưỡng chi tiêu để đạt — null nếu đã ở hạng cao nhất. */
  nextMemberLevel?: MemberLevel | null
  nextLevelThreshold?: number | null
  createdAt: string
}

export interface AuthResponse {
  accessToken: string
  refreshToken: string
  /** Backend đặt bằng TTL refresh token (giây) — không dùng để tính hạn access token. */
  accessTokenExpiresIn: number
  user: UserResponse
}

export interface LoginRequest {
  email: string
  password: string
}

export interface RegisterRequest {
  email: string
  password: string
  fullName: string
  phone?: string
  /** Mã OTP 6 chữ số xác thực email, do backend gửi (bắt buộc từ V24). */
  otpCode: string
}

/** Gửi mã OTP trước khi đăng ký — trả về chung, tránh lộ email. */
export interface SendRegisterOtpResponse {
  email: string
  message: string
}

/** Đăng ký xác thực email bằng OTP — tài khoản được kích hoạt luôn, không cần link. */
export interface RegisterResponse {
  email: string
  message: string
}

export interface ForgotPasswordRequest {
  email: string
}

/** Anti-enumeration: luôn trả về chung, không cho biết email tồn tại. */
export interface ForgotPasswordResponse {
  email: string
  message: string
}

export interface ResetPasswordRequest {
  token: string
  newPassword: string
}

export interface ResetPasswordResponse {
  message: string
}

export interface VerifyEmailRequest {
  token: string
}

export interface VerifyEmailResponse {
  email: string
  verified: boolean
}

export interface ResendVerificationResponse {
  email: string
  message: string
}

export interface RefreshRequest {
  refreshToken: string
}

/** Frontend lấy URL đăng nhập Google từ backend (tránh lộ/khác biệt base URL). */
export interface GoogleAuthUrlResponse {
  enabled: boolean
  url: string
}

export interface UpdateProfileRequest {
  fullName: string
  phone?: string | null
  avatarUrl?: string | null
  preferredCategories?: string[]
  interestedSkills?: string[]
  readingLevel?: string | null
  bio?: string | null
}

export interface ChangePasswordRequest {
  currentPassword: string
  newPassword: string
}

export interface AdminCreateUserRequest {
  email: string
  password: string
  fullName: string
  phone?: string
  roleCode: string
}

export interface AdminUpdateUserRequest {
  fullName?: string
  /** Chuỗi rỗng = xoá số điện thoại; null = giữ nguyên. */
  phone?: string | null
  avatarUrl?: string | null
  roleCode?: string
}

/** Body khi admin khoá tài khoản — lý do được ghi vào email gửi người dùng. */
export interface AdminLockUserRequest {
  reason?: string
}

export interface UserListQuery {
  query?: string
  status?: UserStatus | ''
  /** Tab vai trò (ADMIN / CUSTOMER) — lọc ở server để phân trang và tổng số đúng. */
  role?: string
  page?: number
  size?: number
}

export const ROLE_CODES = ['ADMIN', 'CUSTOMER'] as const
