/* eslint-disable react-refresh/only-export-components */
import { lazy, Suspense, type ComponentType } from 'react'
import { createBrowserRouter, Navigate } from 'react-router-dom'
import { CustomerLayout as StorefrontLayout } from '@/app/layouts/CustomerLayout.tsx'
import { AdminLayout } from '@/app/layouts/AdminLayout.tsx'
import { NotFoundPage } from '@/app/pages/NotFoundPage.tsx'
import { BookComposeRedirect } from '@/app/pages/BookComposeRedirect.tsx'
import { GuestOnly, RequireAdmin, RequireAuth, RequireAuthOrTrack } from '@/app/guards.tsx'
import { LoadingState } from '@/features/shared/ui/LoadingState.tsx'

function Loadable(Component: ComponentType) {
  return (
    <Suspense fallback={<LoadingState label="Đang tải trang…" />}>
      <Component />
    </Suspense>
  )
}

// Code splitting các page routes (giảm initial bundle size < 200KB)
const HomePage = lazy(() => import('@/features/books/pages/HomePage.tsx').then((m) => ({ default: m.HomePage })))
const BookListPage = lazy(() => import('@/features/books/pages/BookListPage.tsx').then((m) => ({ default: m.BookListPage })))
const BookDetailPage = lazy(() => import('@/features/books/pages/BookDetailPage.tsx').then((m) => ({ default: m.BookDetailPage })))
const LoginPage = lazy(() => import('@/features/auth/pages/LoginPage.tsx').then((m) => ({ default: m.LoginPage })))
const RegisterPage = lazy(() => import('@/features/auth/pages/RegisterPage.tsx').then((m) => ({ default: m.RegisterPage })))
const ForgotPasswordPage = lazy(() => import('@/features/auth/pages/ForgotPasswordPage.tsx').then((m) => ({ default: m.ForgotPasswordPage })))
const ResetPasswordPage = lazy(() => import('@/features/auth/pages/ResetPasswordPage.tsx').then((m) => ({ default: m.ResetPasswordPage })))
const ProfilePage = lazy(() => import('@/features/auth/pages/ProfilePage.tsx').then((m) => ({ default: m.ProfilePage })))
const CartPage = lazy(() => import('@/features/cart/pages/CartPage.tsx').then((m) => ({ default: m.CartPage })))
const CheckoutPage = lazy(() => import('@/features/orders/pages/CheckoutPage.tsx').then((m) => ({ default: m.CheckoutPage })))
const CheckoutSuccessPage = lazy(() => import('@/features/orders/pages/CheckoutSuccessPage.tsx').then((m) => ({ default: m.CheckoutSuccessPage })))
const TrackOrderPage = lazy(() => import('@/features/orders/pages/TrackOrderPage.tsx').then((m) => ({ default: m.TrackOrderPage })))
const OrdersPage = lazy(() => import('@/features/orders/pages/OrdersPage.tsx').then((m) => ({ default: m.OrdersPage })))
const OrderDetailPage = lazy(() => import('@/features/orders/pages/OrderDetailPage.tsx').then((m) => ({ default: m.OrderDetailPage })))
const AiAssistantPage = lazy(() => import('@/features/ai/pages/AiAssistantPage.tsx').then((m) => ({ default: m.AiAssistantPage })))
const WishlistPage = lazy(() => import('@/features/favorites/pages/WishlistPage.tsx').then((m) => ({ default: m.WishlistPage })))
const MyVouchersPage = lazy(() => import('@/features/vouchers/pages/MyVouchersPage.tsx').then((m) => ({ default: m.MyVouchersPage })))
const PolicyPage = lazy(() => import('@/features/shared/pages/PolicyPage.tsx').then((m) => ({ default: m.PolicyPage })))

// Admin routes
const AdminDashboardPage = lazy(() => import('@/features/admin/pages/AdminDashboardPage.tsx').then((m) => ({ default: m.AdminDashboardPage })))
const BooksAdminPage = lazy(() => import('@/features/admin/pages/BooksAdminPage.tsx').then((m) => ({ default: m.BooksAdminPage })))
const CategoriesAdminPage = lazy(() => import('@/features/admin/pages/CategoriesAdminPage.tsx').then((m) => ({ default: m.CategoriesAdminPage })))
const AuthorsAdminPage = lazy(() => import('@/features/admin/pages/AuthorsAdminPage.tsx').then((m) => ({ default: m.AuthorsAdminPage })))
const PublishersAdminPage = lazy(() => import('@/features/admin/pages/PublishersAdminPage.tsx').then((m) => ({ default: m.PublishersAdminPage })))
const UsersAdminPage = lazy(() => import('@/features/admin/pages/UsersAdminPage.tsx').then((m) => ({ default: m.UsersAdminPage })))
const AdminOrdersPage = lazy(() => import('@/features/admin/pages/AdminOrdersPage.tsx').then((m) => ({ default: m.AdminOrdersPage })))
const AdminOrderDetailPage = lazy(() => import('@/features/admin/pages/AdminOrderDetailPage.tsx').then((m) => ({ default: m.AdminOrderDetailPage })))
const EmailTemplatesPage = lazy(() => import('@/features/admin/pages/EmailTemplatesPage.tsx').then((m) => ({ default: m.EmailTemplatesPage })))
const VouchersAdminPage = lazy(() => import('@/features/admin/pages/VouchersAdminPage.tsx').then((m) => ({ default: m.VouchersAdminPage })))
const StorefrontAdminPage = lazy(() => import('@/features/admin/pages/StorefrontAdminPage.tsx').then((m) => ({ default: m.StorefrontAdminPage })))
const AuditLogsAdminPage = lazy(() => import('@/features/admin/pages/AuditLogsAdminPage.tsx').then((m) => ({ default: m.AuditLogsAdminPage })))
const AiAdminPage = lazy(() => import('@/features/admin/pages/AiAdminPage.tsx').then((m) => ({ default: m.AiAdminPage })))
const ReportsAdminPage = lazy(() => import('@/features/admin/pages/reports/ReportsAdminPage.tsx').then((m) => ({ default: m.ReportsAdminPage })))
const ArchitectureVisualizerPage = lazy(() => import('@/features/architecture-visualizer/pages/ArchitectureVisualizerPage.tsx').then((m) => ({ default: m.ArchitectureVisualizerPage })))

/**
 * Router config (2026 SaaS Monolith Architecture):
 * - Nhánh 1: StorefrontLayout (Khách hàng & Bán hàng)
 * - Nhánh 2: AdminLayout (Quản trị SaaS Độc lập 100vh, bảo vệ bởi RequireAdmin)
 */
export const router = createBrowserRouter([
  // 1. STOREFRONT ROUTES (Header glassmorphic + Store Footer)
  {
    path: '/',
    element: <StorefrontLayout />,
    children: [
      { index: true, element: Loadable(HomePage) },
      { path: 'books', element: Loadable(BookListPage) },
      { path: 'search', element: Loadable(BookListPage) },
      // Chính sách tĩnh (footer): điều khoản, bảo mật, đổi trả, vận chuyển
      { path: 'chinh-sach/:slug', element: Loadable(PolicyPage) },
      { path: 'books/:idOrSlug', element: Loadable(BookDetailPage) },
      {
        // Trang AI đầy đủ vẫn giữ (link từ footer/chi tiết sách); bong bóng chat
        // ở trang chủ & kho sách là lối vào nhanh. Cả khách vãng lai đều dùng được.
        path: 'ai',
        element: Loadable(AiAssistantPage),
      },
      {
        path: 'ai/rag',
        element: <Navigate to="/ai" replace />,
      },
      {
        path: 'login',
        element: (
          <GuestOnly>
            {Loadable(LoginPage)}
          </GuestOnly>
        ),
      },
      {
        path: 'register',
        element: (
          <GuestOnly>
            {Loadable(RegisterPage)}
          </GuestOnly>
        ),
      },
      {
        path: 'forgot-password',
        element: (
          <GuestOnly>
            {Loadable(ForgotPasswordPage)}
          </GuestOnly>
        ),
      },
      {
        path: 'reset-password',
        element: (
          <GuestOnly>
            {Loadable(ResetPasswordPage)}
          </GuestOnly>
        ),
      },
      {
        // Giỏ khách (localStorage) xem được cả khi chưa đăng nhập
        path: 'cart',
        element: Loadable(CartPage),
      },
      {
        path: 'checkout',
        element: Loadable(CheckoutPage),
      },
      {
        path: 'checkout/success/:id',
        element: Loadable(CheckoutSuccessPage),
      },
      {
        path: 'orders/track',
        element: Loadable(TrackOrderPage),
      },
      {
        path: 'wishlist',
        element: (
          <RequireAuth>
            {Loadable(WishlistPage)}
          </RequireAuth>
        ),
      },
      {
        path: 'vouchers',
        element: (
          <RequireAuth>
            {Loadable(MyVouchersPage)}
          </RequireAuth>
        ),
      },
      {
        path: 'orders',
        element: (
          <RequireAuth>
            {Loadable(OrdersPage)}
          </RequireAuth>
        ),
      },
      {
        // Khách vãng lai bấm vào (link email/bookmark) → trang tra cứu công khai,
        // không bị đá sang màn hình đăng nhập.
        path: 'orders/:id',
        element: (
          <RequireAuthOrTrack>
            {Loadable(OrderDetailPage)}
          </RequireAuthOrTrack>
        ),
      },
      {
        path: 'profile',
        element: (
          <RequireAuth>
            {Loadable(ProfilePage)}
          </RequireAuth>
        ),
      },
    ],
  },

  // 2. ADMIN SAAS DASHBOARD (Hoàn toàn độc lập, Full viewport 100vh)
  {
    path: '/admin',
    element: (
      <RequireAdmin>
        <AdminLayout />
      </RequireAdmin>
    ),
    children: [
      { index: true, element: Loadable(AdminDashboardPage) },
      { path: 'books', element: Loadable(BooksAdminPage) },
      // Biểu mẫu thêm/sửa sách giờ là popup đè lên danh sách (`?compose=`). Hai
      // đường dẫn cũ vẫn giữ để link đã lưu/bookmark/phím tắt cũ chạy được.
      { path: 'books/new', element: <Navigate to="/admin/books?compose=new" replace /> },
      { path: 'books/:id/edit', element: <BookComposeRedirect /> },
      { path: 'categories', element: Loadable(CategoriesAdminPage) },
      { path: 'authors', element: Loadable(AuthorsAdminPage) },
      { path: 'publishers', element: Loadable(PublishersAdminPage) },
      { path: 'users', element: Loadable(UsersAdminPage) },
      { path: 'orders', element: Loadable(AdminOrdersPage) },
      { path: 'orders/:id', element: Loadable(AdminOrderDetailPage) },
      { path: 'vouchers', element: Loadable(VouchersAdminPage) },
      { path: 'banners', element: <Navigate to="/admin/storefront" replace /> },
      { path: 'storefront', element: Loadable(StorefrontAdminPage) },
      { path: 'reports', element: Loadable(ReportsAdminPage) },
      { path: 'audit-logs', element: Loadable(AuditLogsAdminPage) },
      { path: 'email-templates', element: Loadable(EmailTemplatesPage) },
      { path: 'ai', element: Loadable(AiAdminPage) },
      { path: 'documents', element: <Navigate to="/admin/books" replace /> },
      // URL admin gõ sai → quay về dashboard thay vì bị đá ra trang chủ cửa hàng.
      { path: '*', element: <Navigate to="/admin" replace /> },
    ],
  },

  // 3. MÔ PHỎNG KIẾN TRÚC — Độc lập, không thuộc Storefront/Admin (không vào menu/taskbar)
  {
    path: '/architecture',
    element: Loadable(ArchitectureVisualizerPage),
  },

  // 4. FALLBACK
  { path: '*', element: <NotFoundPage /> },
])
