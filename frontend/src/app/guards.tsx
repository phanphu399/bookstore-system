import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import { useAuth } from '@/app/hooks/useAuth.ts'
import { homeAfterLogin } from '@/lib/auth-redirect.ts'
import { PageSpinner } from '@/features/shared/ui/Spinner.tsx'
import { ForbiddenPage } from '@/app/pages/ForbiddenPage.tsx'

/**
 * Route guards (docs 05 §5). Chờ nạp phiên xong mới quyết định điều hướng
 * để tránh nhấp nháy khi F5.
 */
export function GuestOnly({ children }: { children: ReactNode }) {
  const { isAuthenticated, user, isLoading } = useAuth()
  if (isLoading) return <PageSpinner label="Đang kiểm tra phiên đăng nhập…" />
  // Đã đăng nhập mà vẫn vào /login: admin về dashboard, khách về trang chủ.
  if (isAuthenticated) return <Navigate to={homeAfterLogin(user)} replace />
  return <>{children}</>
}

export function RequireAuth({ children }: { children: ReactNode }) {
  const { isAuthenticated, isLoading } = useAuth()
  const location = useLocation()
  if (isLoading) return <PageSpinner label="Đang kiểm tra phiên đăng nhập…" />
  if (!isAuthenticated) {
    return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />
  }
  return <>{children}</>
}

/**
 * Chi tiết đơn hàng: đã đăng nhập → vào trang; khách vãng lai (ví dụ bấm link
 * trong email) → chuyển thẳng trang tra cứu công khai thay vì màn hình đăng nhập.
 */
export function RequireAuthOrTrack({ children }: { children: ReactNode }) {
  const { isAuthenticated, isLoading } = useAuth()
  if (isLoading) return <PageSpinner label="Đang kiểm tra phiên đăng nhập…" />
  if (!isAuthenticated) return <Navigate to="/orders/track" replace />
  return <>{children}</>
}

export function RequireAdmin({ children }: { children: ReactNode }) {
  const { isAuthenticated, isAdmin, isLoading } = useAuth()
  const location = useLocation()
  if (isLoading) return <PageSpinner label="Đang kiểm tra quyền truy cập…" />
  if (!isAuthenticated) {
    return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />
  }
  if (!isAdmin) return <ForbiddenPage />
  return <>{children}</>
}
