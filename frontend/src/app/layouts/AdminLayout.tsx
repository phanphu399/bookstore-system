import { useEffect, useState } from 'react'
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom'
import {
  ChevronRight,
  LayoutTemplate,
  LogOut,
  Menu,
  PanelLeftClose,
  PanelLeftOpen,
  Shield,
  Sun,
  Moon,
  X,
} from 'lucide-react'
import { useAuth } from '@/app/hooks/useAuth.ts'
import { useTheme } from '@/app/hooks/useTheme.ts'
import { Button } from '@/features/shared/ui/Button.tsx'
import { UserAvatar } from '@/features/shared/ui/UserAvatar.tsx'
import { AdminCommandPalette } from '@/features/admin/components/AdminCommandPalette.tsx'
import { AdminNotifications } from '@/features/admin/components/AdminNotifications.tsx'
import { StorefrontPreviewDialog } from '@/features/admin/components/StorefrontPreviewDialog.tsx'
import {
  ADMIN_HOME,
  ADMIN_NAV_GROUPS,
  adminPageTitle,
  adminRoleLabel,
} from '@/features/admin/nav.ts'
import { STOREFRONT_HOME } from '@/lib/storefront-links.ts'
import { cn } from '@/lib/utils.ts'

/**
 * AdminLayout — Chuẩn SaaS Dashboard 2026:
 * - Layout hoàn toàn độc lập (Standalone 100vh Full Viewport).
 * - Left Sidebar phong cách Dark Slate sang trọng, hỗ trợ thu gọn (Collapsible).
 * - Topbar phẳng với Breadcrumb động, tìm kiếm nhanh, Dark/Light Mode, Thông báo.
 * - Content Area cuộn độc lập với nền xám dịu mắt, padding khoa học.
 */
export function AdminLayout() {
  const { theme, toggleTheme } = useTheme()
  const { user, signOut } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()

  // Trạng thái thu gọn Sidebar trên Desktop (lưu localStorage)
  const [isCollapsed, setIsCollapsed] = useState(() => {
    return localStorage.getItem('admin_sidebar_collapsed') === 'true'
  })

  // Trạng thái Mobile Drawer
  const [mobileOpen, setMobileOpen] = useState(false)

  // Khung xem trước cửa hàng (mở đè, không rời khỏi dashboard)
  const [storefrontPreviewOpen, setStorefrontPreviewOpen] = useState(false)

  // Đóng drawer mobile
  useEffect(() => {
    localStorage.setItem('admin_sidebar_collapsed', String(isCollapsed))
  }, [isCollapsed])

  useEffect(() => {
    setMobileOpen(false)
  }, [location.pathname])

  useEffect(() => {
    if (!mobileOpen) return
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setMobileOpen(false)
    }
    document.addEventListener('keydown', onKeyDown)
    const previousOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    return () => {
      document.removeEventListener('keydown', onKeyDown)
      document.body.style.overflow = previousOverflow
    }
  }, [mobileOpen])

  const onLogout = async () => {
    await signOut()
    navigate('/')
  }

  // Tiêu đề trang hiện tại: breadcrumb topbar + tiêu đề tab trình duyệt
  const currentPageTitle = adminPageTitle(location.pathname)

  useEffect(() => {
    document.title = `${currentPageTitle} · NOVERA Admin`
  }, [currentPageTitle])

  return (
    <div className="flex h-screen w-full max-w-full min-w-0 overflow-hidden bg-slate-100/70 font-sans text-slate-900 dark:text-slate-100 antialiased dark:bg-slate-950 dark:text-slate-100">
      {/* ========================================================================= */}
      {/* 1. DESKTOP LEFT SIDEBAR (Dark Slate Theme, Collapsible)                    */}
      {/* ========================================================================= */}
      <aside
        className={cn(
          'hidden shrink-0 flex-col border-r border-slate-800/80 bg-[#0B0F19] text-slate-300 transition-all duration-300 ease-in-out lg:flex',
          isCollapsed ? 'w-20' : 'w-64',
        )}
      >
        {/* Brand / Logo Header */}
        <div className="flex h-16 shrink-0 items-center justify-between border-b border-slate-800/70 px-4">
          <Link to="/admin" className="flex items-center gap-3 overflow-hidden">
            <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-gradient-to-tr from-primary via-indigo-600 to-blue-500 text-white shadow-md shadow-primary/25">
              <Shield className="h-5 w-5" />
            </div>
            {!isCollapsed && (
              <div className="min-w-0">
                <span className="block font-serif text-base font-bold tracking-tight text-white">
                  NOVERA <span className="text-primary font-sans text-xs uppercase tracking-wider font-extrabold">Admin</span>
                </span>
                <span className="flex items-center gap-1.5 text-[10px] text-slate-400">
                  <span className="h-1.5 w-1.5 rounded-full bg-emerald-500 animate-pulse" />
                  Trung tâm điều khiển
                </span>
              </div>
            )}
          </Link>
          {!isCollapsed && (
            <button
              type="button"
              onClick={() => setIsCollapsed(true)}
              title="Thu gọn menu"
              className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-800 hover:text-white transition-colors"
            >
              <PanelLeftClose className="h-4 w-4" />
            </button>
          )}
        </div>

        {/* Navigation Menu Groups (Scrollable) — trang chủ đứng độc lập, sau đó 4 nhóm */}
        <div className="flex-1 overflow-y-auto px-3 py-4 space-y-6 scrollbar-thin scrollbar-thumb-slate-800">
          <div className="space-y-1.5">
            {(() => {
              const Icon = ADMIN_HOME.icon
              return (
                <NavLink
                  to={ADMIN_HOME.to}
                  end={ADMIN_HOME.end}
                  title={isCollapsed ? ADMIN_HOME.label : undefined}
                  className={({ isActive }) =>
                    cn(
                      'group flex items-center rounded-xl text-sm font-medium transition-all duration-200',
                      isCollapsed ? 'justify-center p-2.5' : 'gap-3 px-3 py-2.5',
                      isActive
                        ? 'bg-gradient-to-r from-primary to-indigo-600 text-white shadow-sm shadow-primary/30 font-semibold'
                        : 'text-slate-400 hover:bg-slate-800/70 hover:text-white',
                    )
                  }
                >
                  <Icon className="h-4 w-4 shrink-0 transition-transform group-hover:scale-110" />
                  {!isCollapsed && <span className="flex-1 truncate">{ADMIN_HOME.label}</span>}
                </NavLink>
              )
            })()}
          </div>

          {ADMIN_NAV_GROUPS.map((group) => (
            <div key={group.title} className="space-y-1.5">
              {!isCollapsed ? (
                <div className="px-3 text-[10px] font-bold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  {group.title}
                </div>
              ) : (
                <div className="my-2 border-t border-slate-800/60" />
              )}

              {group.items.map((item) => {
                const Icon = item.icon
                return (
                  <NavLink
                    key={item.to}
                    to={item.to}
                    end={item.end}
                    title={isCollapsed ? item.label : undefined}
                    className={({ isActive }) =>
                      cn(
                        'group flex items-center rounded-xl text-sm font-medium transition-all duration-200',
                        isCollapsed ? 'justify-center p-2.5' : 'gap-3 px-3 py-2.5',
                        isActive
                          ? 'bg-gradient-to-r from-primary to-indigo-600 text-white shadow-sm shadow-primary/30 font-semibold'
                          : 'text-slate-400 hover:bg-slate-800/70 hover:text-white',
                      )
                    }
                  >
                    <Icon className="h-4 w-4 shrink-0 transition-transform group-hover:scale-110" />
                    {!isCollapsed && <span className="flex-1 truncate">{item.label}</span>}
                  </NavLink>
                )
              })}
            </div>
          ))}
        </div>

        {/* Sidebar Footer (Return to Store & User Profile) */}
        <div className="shrink-0 border-t border-slate-800/80 p-3 space-y-2.5 bg-[#090D15]">
          {/* Nút bung rộng khi đang thu gọn */}
          {isCollapsed && (
            <button
              type="button"
              onClick={() => setIsCollapsed(false)}
              title="Mở rộng menu"
              className="flex w-full items-center justify-center rounded-xl p-2.5 text-slate-400 hover:bg-slate-800 hover:text-white transition-colors"
            >
              <PanelLeftOpen className="h-4 w-4" />
            </button>
          )}

          {/* Admin User Card */}
          <div
            className={cn(
              'flex items-center rounded-xl bg-slate-800/50 border border-slate-800/60',
              isCollapsed ? 'justify-center p-2' : 'justify-between p-2.5 gap-2',
            )}
          >
            <div className="flex items-center gap-2.5 min-w-0">
              <UserAvatar
                name={user?.fullName ?? 'Admin'}
                avatarUrl={user?.avatarUrl}
                size="sm"
                showStatusDot={true}
              />
              {!isCollapsed && (
                <div className="min-w-0">
                  <p className="truncate text-xs font-semibold text-white">
                    {user?.fullName ?? 'Quản trị viên'}
                  </p>
                  <p className="truncate text-[10px] text-slate-400">
                    {adminRoleLabel(user?.roles?.[0])}
                  </p>
                </div>
              )}
            </div>

            {/* Đăng xuất: luôn hiện kể cả khi sidebar thu gọn (icon) */}
            <button
              type="button"
              onClick={onLogout}
              title="Đăng xuất"
              className={cn(
                'flex items-center justify-center rounded-lg text-slate-400 hover:bg-rose-500/20 hover:text-rose-400 transition-colors shrink-0',
                isCollapsed ? 'h-8 w-full' : 'h-7 w-7',
              )}
            >
              <LogOut className="h-3.5 w-3.5" />
            </button>
          </div>
        </div>
      </aside>

      {/* ========================================================================= */}
      {/* 2. MOBILE DRAWER (Off-canvas trượt cho điện thoại & tablet)               */}
      {/* ========================================================================= */}
      {mobileOpen && (
        <div className="fixed inset-0 z-50 flex lg:hidden">
          <div
            className="fixed inset-0 bg-black/60 backdrop-blur-xs transition-opacity"
            onClick={() => setMobileOpen(false)}
          />
          <div className="relative flex w-[min(18rem,84vw)] flex-col bg-[#0B0F19] text-slate-300 shadow-2xl z-10">
            {/* Header */}
            <div className="safe-area-top flex min-h-16 items-center justify-between border-b border-slate-800/80 px-4">
              <div className="flex items-center gap-2.5">
                <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-gradient-to-tr from-primary to-indigo-600 text-white">
                  <Shield className="h-5 w-5" />
                </div>
                <span className="font-serif font-bold text-white text-base">NOVERA Admin</span>
              </div>
              <button
                type="button"
                onClick={() => setMobileOpen(false)}
                className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-800 hover:text-white"
              >
                <X className="h-5 w-5" />
              </button>
            </div>

            {/* Menu Links */}
            <div className="flex-1 overflow-y-auto p-4 space-y-6">
              <div className="space-y-1">
                {(() => {
                  const Icon = ADMIN_HOME.icon
                  return (
                    <NavLink
                      to={ADMIN_HOME.to}
                      end={ADMIN_HOME.end}
                      onClick={() => setMobileOpen(false)}
                      className={({ isActive }) =>
                        cn(
                          'flex items-center gap-3 rounded-xl px-3.5 py-2.5 text-sm font-medium transition-colors',
                          isActive
                            ? 'bg-primary text-white font-semibold shadow-sm'
                            : 'text-slate-400 hover:bg-slate-800/70 hover:text-white',
                        )
                      }
                    >
                      <Icon className="h-4 w-4 shrink-0" />
                      <span className="flex-1 truncate">{ADMIN_HOME.label}</span>
                    </NavLink>
                  )
                })()}
              </div>

              {ADMIN_NAV_GROUPS.map((group) => (
                <div key={group.title} className="space-y-1">
                  <div className="px-3 text-[10px] font-bold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                    {group.title}
                  </div>
                  {group.items.map((item) => {
                    const Icon = item.icon
                    return (
                      <NavLink
                        key={item.to}
                        to={item.to}
                        end={item.end}
                        onClick={() => setMobileOpen(false)}
                        className={({ isActive }) =>
                          cn(
                            'flex items-center gap-3 rounded-xl px-3.5 py-2.5 text-sm font-medium transition-colors',
                            isActive
                              ? 'bg-primary text-white font-semibold shadow-sm'
                              : 'text-slate-400 hover:bg-slate-800/70 hover:text-white',
                          )
                        }
                      >
                        <Icon className="h-4 w-4 shrink-0" />
                        <span className="flex-1 truncate">{item.label}</span>
                      </NavLink>
                    )
                  })}
                </div>
              ))}
            </div>

            {/* Mobile Footer */}
            <div className="border-t border-slate-800/80 p-4 bg-[#090D15]">
              <Button
                variant="destructive"
                size="sm"
                onClick={onLogout}
                className="w-full justify-center gap-2 text-xs"
              >
                <LogOut className="h-3.5 w-3.5" />
                Đăng xuất Admin
              </Button>
            </div>
          </div>
        </div>
      )}

      {/* ========================================================================= */}
      {/* 3. MAIN WORKSPACE (Topbar + Scrollable Content)                            */}
      {/* ========================================================================= */}
      <div className="flex min-w-0 flex-1 flex-col overflow-hidden">
        {/* Topbar Phẳng Chuẩn SaaS */}
        <header className="safe-area-top sticky top-0 z-20 flex min-h-16 shrink-0 items-center justify-between gap-4 border-b border-border/80 bg-card/85 px-4 backdrop-blur-md sm:px-6 lg:px-8">
          {/* Left: Mobile trigger & Breadcrumb */}
          <div className="flex items-center gap-3 min-w-0">
            <button
              type="button"
              onClick={() => setMobileOpen(true)}
              className="rounded-xl border border-border p-2 text-muted-foreground hover:bg-muted lg:hidden"
              aria-label="Mở menu quản trị"
            >
              <Menu className="h-5 w-5" />
            </button>

            {/* Dynamic Breadcrumb — bỏ chữ "Quản trị" trên màn hình nhỏ để nút bên phải
                còn đủ chỗ, tránh topbar bị chật và phải cuộn ngang. */}
            <nav className="flex items-center gap-2 text-xs text-muted-foreground min-w-0 truncate">
              <Link
                to="/admin"
                className="font-medium hover:text-foreground transition-colors flex items-center gap-1.5"
              >
                <Shield className="h-3.5 w-3.5 text-primary shrink-0" />
                <span className="hidden sm:inline">Quản trị</span>
              </Link>
              <ChevronRight className="hidden h-3 w-3 shrink-0 opacity-40 sm:block" />
              <span className="font-semibold text-foreground truncate">{currentPageTitle}</span>
            </nav>
          </div>

          {/* Right: Actions, Search, Notifications, Theme, Profile */}
          <div className="flex items-center gap-2 sm:gap-3 shrink-0">
            {/* Command Palette: Tìm nhanh sách & trang (Ctrl+K)*/}
            <AdminCommandPalette />

            {/* Mở khung xem trước cửa hàng ngay tại chỗ: admin soi được trang chủ, tìm
                kiếm, danh mục… mà không rời khỏi dashboard. */}
            <button
              type="button"
              onClick={() => setStorefrontPreviewOpen(true)}
              title="Xem trước cửa hàng"
              aria-label="Xem trước cửa hàng"
              className="inline-flex h-9 w-9 items-center justify-center rounded-full border border-border bg-background text-foreground transition-colors hover:bg-muted/80 shadow-2xs"
            >
              <LayoutTemplate className="h-4 w-4 text-emerald-600 dark:text-emerald-400" />
            </button>

            {/* Notifications (đếm thật: đơn chờ + đánh giá chờ duyệt) */}
            <AdminNotifications />

            {/* Dark / Light Mode Switch */}
            <button
              type="button"
              className="rounded-full border border-border/70 p-2 text-muted-foreground hover:bg-muted hover:text-foreground transition-colors"
              onClick={toggleTheme}
              title={theme === 'dark' ? 'Giao diện sáng' : 'Giao diện tối'}
            >
              {theme === 'dark' ? (
                <Sun className="h-4 w-4" />
              ) : (
                <Moon className="h-4 w-4" />
              )}
            </button>

            {/* User Avatar Chip */}
            <div className="hidden sm:flex items-center gap-2 pl-2 border-l border-border/70">
              <UserAvatar
                name={user?.fullName ?? 'Admin'}
                avatarUrl={user?.avatarUrl}
                size="sm"
                showStatusDot={true}
              />
              <div className="text-left hidden xl:block">
                <p className="text-xs font-bold leading-tight text-foreground truncate max-w-[120px]">
                  {user?.fullName ?? 'Admin'}
                </p>
                <p className="text-[10px] text-emerald-600 dark:text-emerald-400 font-medium leading-tight">
                  Online
                </p>
              </div>
            </div>
          </div>
        </header>

        {/* Content Area Cuộn Độc Lập 100% */}
        <main className="flex-1 min-w-0 overflow-y-auto bg-slate-50/70 p-4 sm:p-6 lg:p-8 dark:bg-slate-950">
          <div className="mx-auto w-full max-w-7xl min-w-0">
            <Outlet />
          </div>
        </main>
      </div>

      {/* Khung xem trước cửa hàng — nằm ngoài dashboard nhưng vẫn trong trang admin. */}
      <StorefrontPreviewDialog
        open={storefrontPreviewOpen}
        url={STOREFRONT_HOME}
        title="Trang chủ cửa hàng"
        subtitle="Xem trước toàn bộ giao diện khách hàng — bấm bên trong để di chuyển tự do"
        onClose={() => setStorefrontPreviewOpen(false)}
      />
    </div>
  )
}
