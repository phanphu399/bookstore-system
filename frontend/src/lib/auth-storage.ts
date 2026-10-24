/**
 * Lưu trữ token trong localStorage — tách riêng để tránh vòng import
 * giữa axios client và AuthProvider (docs 12 §4).
 */
const ACCESS_KEY = 'accessToken'
const REFRESH_KEY = 'refreshToken'

export const AUTH_LOGOUT_EVENT = 'auth:logout'

export const tokenStorage = {
  getAccessToken(): string | null {
    return localStorage.getItem(ACCESS_KEY)
  },
  getRefreshToken(): string | null {
    return localStorage.getItem(REFRESH_KEY)
  },
  set(accessToken: string, refreshToken: string): void {
    localStorage.setItem(ACCESS_KEY, accessToken)
    localStorage.setItem(REFRESH_KEY, refreshToken)
  },
  clear(): void {
    localStorage.removeItem(ACCESS_KEY)
    localStorage.removeItem(REFRESH_KEY)
  },
}

/** Phát sự kiện để AuthProvider đăng xuất khi refresh token hết hạn. */
export function emitLogout(): void {
  tokenStorage.clear()
  window.dispatchEvent(new CustomEvent(AUTH_LOGOUT_EVENT))
}
