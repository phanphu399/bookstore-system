import axios from 'axios'
import type { ApiError } from '@/types/api'
import { env } from '@/lib/env.ts'
import { emitLogout, tokenStorage } from '@/lib/auth-storage.ts'

/**
 * Axios instance dùng chung (docs 05 §5).
 * - Tự gắn Bearer access token.
 * - Tự refresh 1 lần khi gặp 401 (single-flight) rồi retry request.
 * - Chuẩn hoá mọi lỗi về ApiError.
 */
export const http = axios.create({
  baseURL: env.apiBaseUrl,
  headers: { 'Content-Type': 'application/json' },
  timeout: 30000,
  // Spring nhận mảng dạng `topics=a&topics=b` (indexes: null) thay vì `topics[]=a`.
  paramsSerializer: { indexes: null },
})

const AUTH_FREE_PATHS = [
  '/auth/login',
  '/auth/register',
  '/auth/refresh',
  '/auth/send-register-otp',
  '/auth/forgot-password',
  '/auth/reset-password',
  '/vouchers/featured',
  // Endpoint công khai (site-settings, homepage-config...): 401 tạm thời khi
  // backend đang redeploy không được phép kích hoạt refresh/đăng xuất.
  '/public/',
]

/** Khớp TỪ ĐẦU path — tránh trùng /admin/banners/... khi bỏ qua auth. */
const AUTH_FREE_PREFIXES = [
  // Banner công khai + ghi nhận lượt xem/click (V78).
  '/banners/',
]

function isAuthFree(url?: string): boolean {
  if (!url) return false
  return (
    AUTH_FREE_PREFIXES.some((prefix) => url.startsWith(prefix)) ||
    AUTH_FREE_PATHS.some((path) => url.includes(path))
  )
}

http.interceptors.request.use((config) => {
  const token = tokenStorage.getAccessToken()
  if (token && !isAuthFree(config.url)) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

interface RetriableConfig {
  _retry?: boolean
}

let refreshPromise: Promise<string> | null = null

/** Refresh access token (single-flight dùng chung cho axios lẫn callers fetch thô). */
export async function refreshAccessToken(): Promise<string> {
  const refreshToken = tokenStorage.getRefreshToken()
  if (!refreshToken) throw new Error('missing refresh token')
  const response = await axios.post(`${env.apiBaseUrl}/auth/refresh`, { refreshToken })
  const data = response.data as { accessToken: string; refreshToken: string }
  tokenStorage.set(data.accessToken, data.refreshToken)
  return data.accessToken
}

http.interceptors.response.use(
  (response) => response,
  async (error: unknown) => {
    if (!axios.isAxiosError(error)) return Promise.reject(toApiError(error))

    const config = error.config as (typeof error.config & RetriableConfig) | undefined
    const status = error.response?.status

    if (status === 401 && config && !config._retry && !isAuthFree(config.url)) {
      config._retry = true
      try {
        if (!refreshPromise) {
          refreshPromise = refreshAccessToken().finally(() => {
            refreshPromise = null
          })
        }
        const accessToken = await refreshPromise
        config.headers = config.headers ?? {}
        config.headers.Authorization = `Bearer ${accessToken}`
        return http(config)
      } catch {
        emitLogout()
      }
    }

    if (status === 401 && !isAuthFree(config?.url)) {
      emitLogout()
    }

    // Tài khoản bị khoá ở giữa phiên làm việc (403 ACCOUNT_LOCKED) → buộc đăng xuất.
    // Không áp dụng cho trang login (isAuthFree) để login còn hiện popup giải thích.
    if (status === 403 && !isAuthFree(config?.url) && error.response?.data?.code === 'ACCOUNT_LOCKED') {
      emitLogout()
    }

    return Promise.reject(toApiError(error))
  },
)

/** Chuẩn hoá lỗi bất kỳ (axios/network/ApiError) về ApiError — idempotent: nếu đầu vào
 * đã là ApiError (do interceptor reject sẵn) thì trả nguyên vẹn, không đè code/message. */
export function toApiError(error: unknown): ApiError {
  if (axios.isAxiosError(error)) {
    const data = error.response?.data as Partial<ApiError> | undefined
    if (data && typeof data === 'object' && 'message' in data) {
      return {
        requestId: data.requestId ?? '',
        timestamp: data.timestamp ?? new Date().toISOString(),
        status: data.status ?? error.response?.status ?? 0,
        code: data.code ?? 'ERROR',
        message: data.message ?? 'Đã có lỗi xảy ra',
        fieldErrors: data.fieldErrors,
      }
    }
    return {
      requestId: '',
      timestamp: new Date().toISOString(),
      status: error.response?.status ?? 0,
      code: error.code ?? 'NETWORK_ERROR',
      message:
        error.response?.status && error.response.status >= 500
          ? 'Máy chủ đang gặp sự cố, vui lòng thử lại sau.'
          : 'Không thể kết nối tới máy chủ.',
    }
  }
  if (isApiError(error)) {
    return error
  }
  return {
    requestId: '',
    timestamp: new Date().toISOString(),
    status: 0,
    code: 'UNKNOWN_ERROR',
    message: error instanceof Error ? error.message : 'Đã có lỗi xảy ra',
  }
}

/** Nhận diện object đã ở dạng ApiError (interceptor reject sẵn) để tránh convert 2 lần. */
function isApiError(error: unknown): error is ApiError {
  return (
    typeof error === 'object' &&
    error !== null &&
    !(error instanceof Error) &&
    typeof (error as ApiError).code === 'string' &&
    typeof (error as ApiError).message === 'string'
  )
}

/** Rút gọn lấy message hiển thị. */
export function errorMessage(error: unknown): string {
  return toApiError(error).message
}
