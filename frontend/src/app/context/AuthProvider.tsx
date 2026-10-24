import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { AuthContext } from '@/app/context/auth-context.ts'
import { authApi } from '@/api/auth.ts'
import { meApi } from '@/api/users.ts'
import { toApiError } from '@/api/client.ts'
import { AUTH_LOGOUT_EVENT, tokenStorage } from '@/lib/auth-storage.ts'
import { mergeGuestCartToServer } from '@/features/cart/guest-cart.ts'
import { isAdminUser } from '@/lib/auth-redirect.ts'
import type { AuthResponse, UserResponse } from '@/types/auth.ts'

/**
 * Auth state — nạp /me khi có token, lắng nghe sự kiện refresh thất bại
 * để tự đăng xuất (docs 12-security.md §4).
 */
export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<UserResponse | null>(null)
  const [isLoading, setIsLoading] = useState(true)
  const queryClient = useQueryClient()

  useEffect(() => {
    let active = true
    const bootstrap = async () => {
      if (!tokenStorage.getAccessToken()) {
        setIsLoading(false)
        return
      }
      try {
        const profile = await authApi.me()
        if (active) setUser(profile)
      } catch (error) {
        // Chỉ xoá phiên khi token thực sự không còn hợp lệ (401/403) — lỗi mạng
        // tạm thời không được đăng xuất người dùng.
        if (toApiError(error).status === 401 || toApiError(error).status === 403) {
          tokenStorage.clear()
          if (active) setUser(null)
        }
      } finally {
        if (active) setIsLoading(false)
      }
    }
    void bootstrap()
    return () => {
      active = false
    }
  }, [])

  useEffect(() => {
    const onLogout = () => {
      setUser(null)
      queryClient.clear()
    }
    window.addEventListener(AUTH_LOGOUT_EVENT, onLogout)
    return () => window.removeEventListener(AUTH_LOGOUT_EVENT, onLogout)
  }, [queryClient])

  // Presence realtime: heartbeat mỗi 60s khi đăng nhập để backend ghi last_active_at.
  useEffect(() => {
    if (!user) return
    const send = () => {
      // Tab ẩn/đóng → không tính là đang online.
      if (document.visibilityState === 'hidden') return
      meApi.heartbeat().catch(() => {
        // Lỗi mạng/heartbeat không được làm ảnh hưởng phiên.
      })
    }
    const onVisible = () => {
      if (document.visibilityState === 'visible') send()
    }
    send()
    const id = window.setInterval(send, 60_000)
    document.addEventListener('visibilitychange', onVisible)
    return () => {
      window.clearInterval(id)
      document.removeEventListener('visibilitychange', onVisible)
    }
  }, [user])

  const signIn = useCallback((auth: AuthResponse) => {
    tokenStorage.set(auth.accessToken, auth.refreshToken)
    setUser(auth.user)
    // Gộp giỏ khách (localStorage) vào giỏ server — dòng nào lỗi giữ lại trong localStorage
    void mergeGuestCartToServer(queryClient)
  }, [queryClient])

  const refreshUser = useCallback(async () => {
    const profile = await authApi.me()
    setUser(profile)
  }, [])

  const signOut = useCallback(async () => {
    const refreshToken = tokenStorage.getRefreshToken()
    tokenStorage.clear()
    setUser(null)
    queryClient.clear()
    if (refreshToken) {
      try {
        await authApi.logout(refreshToken)
      } catch {
        // Bỏ qua lỗi mạng khi logout — token đã bị xoá phía client.
      }
    }
  }, [queryClient])

  const value = useMemo(
    () => ({
      user,
      isAuthenticated: user != null,
      isAdmin: isAdminUser(user),
      isLoading,
      signIn,
      signOut,
      refreshUser,
    }),
    [user, isLoading, signIn, signOut, refreshUser],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
