import { useState, useEffect } from 'react'
import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { motion, AnimatePresence } from 'framer-motion'
import { CartDrawer } from '@/features/cart/components/CartDrawer.tsx'
import {
  
  BookOpen,
  ChevronDown,
  Compass,
  Eye,
  Heart,
  Home,
  LayoutDashboard,
  LogOut,
  Mail,
  MapPin,
  Menu,
  
  PackageSearch,
  Phone,
  
  Search,
  ShoppingCart,
  Sun,
  Moon,
  TicketPercent,
  User,
  X,
} from 'lucide-react'
import { useAuth } from '@/app/hooks/useAuth.ts'
import { useTheme } from '@/app/hooks/useTheme.ts'

import { useFavorites } from '@/features/favorites/hooks/useFavorites.ts'
import { cartApi } from '@/api/cart.ts'
import { categoriesApi } from '@/api/catalog.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { Button } from '@/features/shared/ui/Button.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { UserAvatar } from '@/features/shared/ui/UserAvatar.tsx'
import { SearchSuggest } from '@/features/shared/components/SearchSuggest.tsx'
import { NotificationBell } from '@/features/notifications/components/NotificationBell.tsx'
import { VoucherWalletBadge } from '@/features/vouchers/components/VoucherWalletBadge.tsx'
import { useGuestCart } from '@/features/cart/hooks/useCartView.ts'
import { AppLogo } from '@/features/shared/components/AppLogo.tsx'
import { useSiteSettings } from '@/features/cms/hooks/useCms.ts'
import { cn } from '@/lib/utils.ts'

/** Cờ đánh dấu "đang nằm trong khung xem trước của trang quản trị". */
export const STOREFRONT_PREVIEW_KEY = 'storefront-preview'

/**
 * Layout khách hàng phong cách retail (tham khảo novera.vn):
 * - Dải khuyến mãi mỏng phía trên + sticky header (logo / tìm kiếm / giỏ hàng)
 * - Thanh danh mục có mega-menu "Danh mục sản phẩm" (danh mục cha → con)
 * - Mobile App-style Bottom Navigation Bar tiện lợi cho thao tác 1 ngón tay
 * - Off-canvas Mobile Drawer trượt mượt mà
 * - Footer đa cột: danh mục thật, hỗ trợ, chính sách, phương thức thanh toán
 */
export function CustomerLayout() {
  const { theme, toggleTheme } = useTheme()
  const { isAuthenticated, isAdmin, user, signOut } = useAuth()
  const navigate = useNavigate()
  const { count: favoriteCount } = useFavorites()
  const { settings } = useSiteSettings()
  const [search, setSearch] = useState('')
  const [drawerOpen, setDrawerOpen] = useState(false)
  const [mobileSearchOpen, setMobileSearchOpen] = useState(false)
  const [cartDrawerOpen, setCartDrawerOpen] = useState(false)
  const [megaOpen, setMegaOpen] = useState(false)
  const [stripIndex, setStripIndex] = useState(0)
  const [isScrolled, setIsScrolled] = useState(false)

  // Bắt sự kiện cuộn trang để làm hiệu ứng Shrinking Header & Glassmorphism
  useEffect(() => {
    const handleScroll = () => {
      setIsScrolled(window.scrollY > 10)
    }
    window.addEventListener('scroll', handleScroll, { passive: true })
    return () => window.removeEventListener('scroll', handleScroll)
  }, [])

  // Dải thông tin trên cùng lấy từ cấu hình website (admin): hotline/email/địa chỉ.
  const stripItems = [
    settings?.hotline ? { icon: Phone, text: `Hotline: ${settings.hotline}` } : null,
    settings?.email ? { icon: Mail, text: settings.email } : null,
    settings?.address ? { icon: MapPin, text: settings.address } : null,
  ].filter((item): item is { icon: typeof Phone; text: string } => item !== null)

  // Xoay dòng thông tin ở dải trên cùng
  useEffect(() => {
    if (stripItems.length === 0) return
    const timer = window.setInterval(
      () => setStripIndex((i) => (i + 1) % stripItems.length),
      4000,
    )
    return () => window.clearInterval(timer)
  }, [stripItems.length])

  // Mở giỏ hàng khi nhận sự kiện thêm giỏ từ bất kỳ component nào
  useEffect(() => {
    const handleOpenCart = () => setCartDrawerOpen(true)
    window.addEventListener('open-cart-drawer', handleOpenCart)
    return () => window.removeEventListener('open-cart-drawer', handleOpenCart)
  }, [])

  const { data: cart } = useQuery({
    queryKey: queryKeys.cart,
    queryFn: cartApi.get,
    enabled: isAuthenticated,
  })

  // Danh mục cho mega-menu, thanh danh mục, drawer mobile và footer
  const { data: categories = [] } = useQuery({
    queryKey: queryKeys.categories,
    queryFn: categoriesApi.list,
    staleTime: 10 * 60_000,
  })
  const parentCategories = categories.filter((c) => c.parentId == null)

  // Đóng mega-menu khi bấm phím Escape
  useEffect(() => {
    if (!megaOpen) return
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setMegaOpen(false)
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [megaOpen])

  // Số dòng giỏ: server khi đã đăng nhập, localStorage khi là khách
  const guestItems = useGuestCart()
  const cartCount = isAuthenticated
    ? (cart?.totalItems ?? 0)
    : guestItems.reduce((sum, item) => sum + item.quantity, 0)
  const stripItem = stripItems.length > 0 ? stripItems[stripIndex % stripItems.length] : null
  const StripIcon = stripItem?.icon ?? null

  const onSearch = (query: string) => {
    const q = query.trim()
    navigate(q ? `/books?q=${encodeURIComponent(q)}` : '/books')
    setDrawerOpen(false)
  }

  const onLogout = async () => {
    await signOut()
    setDrawerOpen(false)
    navigate('/')
  }

  // Khung xem trước của trang quản trị nạp cửa hàng trong iframe (cùng origin
  // nên dùng chung session với admin). Cờ lưu ở sessionStorage để admin bấm
  // tìm kiếm / mở danh mục bên trong khung vẫn ở chế độ xem trước, và tự xoá
  // khi khung bị đóng. Chỉ áp dụng khi đang nằm trong iframe — mở cửa hàng
  // thật ở tab chính thì không bao giờ bị bọc gì.
  const isFramed = typeof window !== 'undefined' && window.self !== window.top
  const isPreview = isFramed && sessionStorage.getItem(STOREFRONT_PREVIEW_KEY) === '1'

  useEffect(() => {
    if (!isFramed) return
    if (new URLSearchParams(window.location.search).get('preview') === 'true') {
      sessionStorage.setItem(STOREFRONT_PREVIEW_KEY, '1')
    }
    return () => sessionStorage.removeItem(STOREFRONT_PREVIEW_KEY)
  }, [isFramed])

  const [previewBannerOpen, setPreviewBannerOpen] = useState(true)

  return (
    <div className="flex min-h-screen flex-col bg-background text-foreground selection:bg-primary/15 selection:text-primary">
      {/* Báo đang ở trong khung xem trước của admin: bấm X để ẩn, không làm mất
          phần nào của cửa hàng nên vẫn xem và dùng được bình thường. */}
      {isPreview && previewBannerOpen && (
        <div className="z-50 flex items-center justify-center gap-3 bg-slate-900 px-4 py-2 text-white">
          <Eye className="h-4 w-4 shrink-0 text-emerald-400" />
          <p className="text-xs font-medium">
            Đang xem trước cửa hàng từ trang quản trị — bạn có thể bấm mọi mục bên
            dưới như trên cửa hàng thật
          </p>
          <button
            type="button"
            onClick={() => setPreviewBannerOpen(false)}
            aria-label="Ẩn dòng nhắc xem trước"
            className="rounded-md p-1 text-white/70 transition-colors hover:bg-white/10 hover:text-white"
          >
            <X className="h-3.5 w-3.5" />
          </button>
        </div>
      )}

      {/* Dải thông tin mỏng phía trên (cuộn theo trang, không sticky) */}
      {stripItem && (
      <div className="relative overflow-hidden bg-gradient-to-r from-primary/95 via-primary to-primary/95 text-primary-foreground shadow-sm">
        <style>{`
          @keyframes strip-shimmer {
            0% { transform: translateX(-100%); }
            100% { transform: translateX(100%); }
          }
        `}</style>
        {/* Animated shimmer effect */}
        <div 
          className="pointer-events-none absolute inset-0 bg-gradient-to-r from-transparent via-white/20 to-transparent"
          style={{ animation: 'strip-shimmer 4s infinite linear' }}
        />
        <div className="mx-auto flex h-10 w-full max-w-[1360px] items-center justify-center gap-2 px-4 text-xs font-bold tracking-wide sm:text-sm sm:px-6">
          <AnimatePresence mode="wait">
            <motion.span
              key={stripIndex}
              initial={{ opacity: 0, y: 15, scale: 0.95 }}
              animate={{ opacity: 1, y: 0, scale: 1 }}
              exit={{ opacity: 0, y: -15, scale: 0.95 }}
              transition={{ duration: 0.4, type: 'spring', bounce: 0.2 }}
              className="inline-flex items-center gap-2 whitespace-nowrap drop-shadow-sm"
            >
              {StripIcon && (
                <StripIcon className="h-4 w-4 shrink-0 text-amber-300" aria-hidden="true" />
              )}
              {stripItem.text}
              <span className="ml-1 hidden h-1.5 w-1.5 rounded-full bg-amber-300 animate-pulse sm:block" />
            </motion.span>
          </AnimatePresence>
        </div>
      </div>
      )}

      {/* Sticky Header: Shrinking & Glassmorphism */}
      <header 
        className={cn(
          "safe-area-top sticky top-0 z-40 transition-all duration-300 ease-in-out border-b",
          isScrolled 
            ? "bg-background/80 backdrop-blur-xl border-border/80 shadow-sm" 
            : "bg-background border-transparent"
        )}
      >
        <div 
          className={cn(
            "mx-auto flex w-full max-w-[1360px] items-center justify-between gap-4 px-4 sm:px-6 transition-all duration-300 ease-in-out",
            isScrolled ? "h-14" : "h-20"
          )}
        >
          {/* Logo */}
          <Link to="/" className="flex shrink-0 items-center group relative">
            {/* Hiệu ứng viền sáng mờ khi hover logo */}
            <div className="absolute inset-0 -inset-x-4 scale-90 rounded-xl bg-primary/0 transition-all duration-500 group-hover:bg-primary/5 group-hover:scale-100" />
            <AppLogo size={isScrolled ? "sm" : "md"} showText={false} className="sm:hidden relative z-10 transition-all duration-300" />
            <AppLogo size={isScrolled ? "sm" : "md"} className="hidden sm:flex relative z-10 transition-all duration-300" />
          </Link>

          {/* Danh mục sản phẩm (Nút Menu Dropdown, desktop) */}
          <div className="hidden lg:block relative group">
            <button
              type="button"
              onClick={() => setMegaOpen((open) => !open)}
              aria-expanded={megaOpen}
              aria-haspopup="true"
              className="group/btn relative inline-flex h-10 overflow-hidden shrink-0 items-center gap-2 rounded-lg bg-primary/5 hover:bg-primary/10 text-primary px-4 text-sm font-bold transition-all duration-300"
            >
              <Menu className="h-4 w-4 transition-transform duration-300 group-hover/btn:scale-110 group-hover/btn:-rotate-3" />
              <span className="relative z-10">Danh mục</span>
              <ChevronDown
                className={cn('h-4 w-4 transition-transform duration-300', megaOpen ? 'rotate-180' : 'group-hover/btn:translate-y-0.5')}
              />
              {/* Hiệu ứng trượt gạch chân (Animated Underline) dưới chữ */}
              <span className="absolute bottom-1.5 left-10 right-8 h-[2px] rounded-full bg-gradient-to-r from-primary to-indigo-500 scale-x-0 origin-left transition-transform duration-300 group-hover/btn:scale-x-100" />
            </button>
          </div>

          {/* Desktop Search Bar with Live Suggestions */}
          <SearchSuggest
            onSubmit={onSearch}
            variant="header"
            className="hidden flex-1 md:block"
            placeholder="Tìm kiếm sách…"
          />

          {/* Right Action Icons — trên điện thoại chỉ giữ tìm kiếm / giỏ hàng / menu.
              Các mục phụ (đổi giao diện, yêu thích, ví voucher, thông báo) chuyển
              vào menu drawer, nếu không cụm icon cứng h-10 w-10 sẽ đẩy nút menu ra
              ngoài màn hình ở 360–430px. */}
          <div className="flex items-center gap-2 sm:gap-3">
            {/* Đơn hàng (Desktop) */}
            <NavLink
              to={isAuthenticated ? '/orders' : '/orders/track'}
              className="hidden lg:flex items-center gap-1.5 text-sm font-medium text-muted-foreground hover:text-foreground transition-colors mr-1"
            >
              <PackageSearch className="h-4 w-4" />
              <span className="hidden xl:inline">{isAuthenticated ? 'Đơn hàng' : 'Theo dõi'}</span>
            </NavLink>

            {/* Admin Portal Switch (if user is Admin) */}
            {isAdmin && (
              <Link
                to="/admin"
                className="hidden xl:inline-flex items-center gap-1.5 rounded-full border border-amber-500/30 bg-amber-500/10 px-3 py-1 text-xs font-semibold text-amber-700 dark:text-amber-300 hover:bg-amber-500/20 transition-colors shadow-2xs"
                title="Truy cập Bảng điều khiển Quản trị"
              >
                <LayoutDashboard className="h-3.5 w-3.5 text-amber-600 dark:text-amber-400" />
                <span>Khu vực Quản trị</span>
              </Link>
            )}
            
            {/* Theme Toggle */}
            <Button
              variant="ghost"
              size="icon"
              className="hidden sm:flex rounded-full h-10 w-10 text-muted-foreground hover:text-foreground"
              onClick={toggleTheme}
              title={theme === 'dark' ? 'Giao diện sáng' : 'Giao diện tối'}
            >
              {theme === 'dark' ? (
                <Sun className="h-5 w-5" />
              ) : (
                <Moon className="h-5 w-5" />
              )}
            </Button>

            {/* Mobile Quick Search Button */}
            <Button
              variant="ghost"
              size="icon"
              className="md:hidden rounded-full h-10 w-10 text-foreground"
              onClick={() => setMobileSearchOpen(!mobileSearchOpen)}
              aria-label={mobileSearchOpen ? 'Đóng tìm kiếm' : 'Tìm kiếm nhanh'}
              title="Tìm kiếm nhanh"
            >
              {mobileSearchOpen ? <X className="h-5 w-5" /> : <Search className="h-5 w-5" />}
            </Button>

            {/* Wishlist Button (có trong menu drawer ở màn hình nhỏ) */}
            {isAuthenticated && (
              <Link
                to={isAuthenticated ? '/wishlist' : '/login'}
                className="relative hidden h-10 w-10 items-center justify-center rounded-full hover:bg-muted/80 transition-colors sm:flex"
                aria-label={`Sách yêu thích${favoriteCount > 0 ? ` (${favoriteCount})` : ''}`}
                title="Sách yêu thích"
              >
                <Heart className={cn('h-5 w-5 transition-colors', favoriteCount > 0 && 'fill-rose-500 text-rose-500')} />
                {favoriteCount > 0 && (
                  <span className="absolute right-1.5 top-1.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-rose-500 px-1 text-[10px] font-bold text-white shadow-xs animate-in zoom-in">
                    {favoriteCount > 99 ? '99+' : favoriteCount}
                  </span>
                )}
              </Link>
            )}

            {/* Cart Drawer Trigger Button — khách cũng có giỏ localStorage */}
            <button
              type="button"
              onClick={() => setCartDrawerOpen(true)}
              className="group/cart relative flex h-10 w-10 items-center justify-center rounded-full transition-colors overflow-hidden"
              aria-label={`Giỏ hàng${cartCount > 0 ? ` (${cartCount})` : ''}`}
            >
              {/* Vòng sáng (Glowing ring) xung quanh nút giỏ hàng */}
              <div className="absolute inset-0 rounded-full bg-gradient-to-tr from-primary/30 to-indigo-500/30 opacity-0 transition-opacity duration-300 group-hover/cart:opacity-100" />
              {cartCount > 0 && (
                <div className="absolute -inset-0.5 animate-pulse rounded-full bg-gradient-to-tr from-primary to-rose-500 opacity-20" />
              )}
              <ShoppingCart className="relative z-10 h-5 w-5 text-foreground transition-transform duration-300 group-hover/cart:scale-110" />
              {cartCount > 0 && (
                <span className="absolute right-1.5 top-1.5 z-20 flex h-4 min-w-4 items-center justify-center rounded-full bg-primary px-1 text-[10px] font-bold text-primary-foreground shadow-xs animate-in zoom-in">
                  {cartCount > 99 ? '99+' : cartCount}
                </span>
              )}
            </button>

            {/* Ví mã giảm giá — chỉ hiện từ sm trở lên, trên điện thoại đã có trong menu
                drawer. Chuông thông báo luôn hiện vì cần theo dõi khi bán hàng. */}
            {isAuthenticated && (
              <span className="hidden sm:block">
                <VoucherWalletBadge />
              </span>
            )}

            {/* Notification Bell (chỉ khi đã đăng nhập) */}
            {isAuthenticated && <NotificationBell />}

            {/* Desktop Auth Controls - Unified User Icon Dropdown */}
            <div className="hidden items-center md:flex">
              <div className="group relative">
                <Link
                  to={isAuthenticated ? '/profile' : '/login'}
                  className="flex h-10 w-10 items-center justify-center rounded-full hover:bg-muted/80 transition-colors"
                  aria-label="Tài khoản"
                >
                  {isAuthenticated ? (
                    <UserAvatar
                      name={user?.fullName ?? 'Khách'}
                      avatarUrl={user?.avatarUrl}
                      size="sm"
                      showStatusDot={true}
                    />
                  ) : (
                    <User className="h-5 w-5 text-foreground" />
                  )}
                </Link>
                
                {/* Dropdown Menu (hiện khi hover vào icon User) */}
                <div className="invisible absolute right-0 top-full z-50 mt-1 w-56 rounded-xl border border-border/70 bg-background p-2 opacity-0 shadow-xl transition-all duration-200 group-hover:visible group-hover:opacity-100">
                  {isAuthenticated ? (
                    <>
                      <div className="mb-2 flex flex-col border-b border-border/60 px-2 pb-2">
                        <span className="truncate text-sm font-bold">{user?.fullName ?? 'Tài khoản'}</span>
                        <span className="truncate text-[11px] text-muted-foreground">{user?.email}</span>
                      </div>
                      <Link to="/profile" className="flex items-center gap-2 rounded-md px-2 py-1.5 text-sm font-medium transition-colors hover:bg-muted/60">
                        <User className="h-4 w-4 text-muted-foreground" /> Hồ sơ cá nhân
                      </Link>
                      <Link to="/orders" className="flex items-center gap-2 rounded-md px-2 py-1.5 text-sm font-medium transition-colors hover:bg-muted/60">
                        <PackageSearch className="h-4 w-4 text-muted-foreground" /> Đơn hàng của tôi
                      </Link>
                      <button onClick={onLogout} className="mt-1 flex w-full items-center gap-2 rounded-md px-2 py-1.5 text-sm font-medium text-destructive transition-colors hover:bg-destructive/10">
                        <LogOut className="h-4 w-4 text-destructive" /> Đăng xuất
                      </button>
                    </>
                  ) : (
                    <div className="flex flex-col gap-2 p-1">
                      <p className="px-1 text-center text-xs text-muted-foreground">Vui lòng đăng nhập để tiếp tục</p>
                      <Button onClick={() => navigate('/login')} className="w-full h-8 text-xs font-semibold shadow-xs">
                        Đăng nhập
                      </Button>
                      <Button variant="outline" onClick={() => navigate('/register')} className="w-full h-8 text-xs font-semibold">
                        Đăng ký tài khoản
                      </Button>
                    </div>
                  )}
                </div>
              </div>
            </div>

            {/* Mobile Hamburger Button */}
            <Button
              variant="ghost"
              size="icon"
              className="lg:hidden rounded-full h-10 w-10"
              onClick={() => setDrawerOpen(true)}
              aria-label="Mở menu điều hướng"
            >
              <Menu className="h-5 w-5" />
            </Button>
          </div>
        </div>

        {/* Mega-menu: danh mục cha → danh mục con */}
        {megaOpen && (
          <div className="absolute left-0 right-0 top-full z-50 border-b border-border/70 bg-background shadow-xl">
            <div className="mx-auto grid w-full max-w-[1360px] grid-cols-4 gap-x-8 gap-y-6 px-6 py-6">
              {parentCategories.map((parent) => {
                const children = categories.filter((c) => c.parentId === parent.id)
                return (
                  <div key={parent.id} className="min-w-0 space-y-2">
                    <Link
                      to={`/books?categoryId=${parent.id}`}
                      onClick={() => setMegaOpen(false)}
                      className="block text-sm font-bold text-foreground hover:text-primary"
                    >
                      {parent.name}
                    </Link>
                    {children.length > 0 && (
                      <ul className="space-y-1.5">
                        {children.slice(0, 6).map((child) => (
                          <li key={child.id}>
                            <Link
                              to={`/books?categoryId=${child.id}`}
                              onClick={() => setMegaOpen(false)}
                              className="block truncate text-xs text-muted-foreground hover:text-primary"
                            >
                              {child.name}
                            </Link>
                          </li>
                        ))}
                      </ul>
                    )}
                  </div>
                )
              })}
            </div>
          </div>
        )}
      </header>

      {/* Lớp phủ khi mở mega-menu: bấm ngoài để đóng (nằm dưới header z-40) */}
      {megaOpen && (
        <div
          className="fixed inset-0 z-30 bg-black/20"
          aria-hidden="true"
          onClick={() => setMegaOpen(false)}
        />
      )}

      {/* 2.1. Mobile Collapsible Quick Search Bar */}
      <AnimatePresence>
        {mobileSearchOpen && (
          <motion.div
            initial={{ height: 0, opacity: 0 }}
            animate={{ height: 'auto', opacity: 1 }}
            exit={{ height: 0, opacity: 0 }}
            transition={{ duration: 0.2 }}
            className="md:hidden border-b border-border/70 bg-background/95 px-4 py-2.5 shadow-xs backdrop-blur-md"
          >
            <SearchSuggest
              onSubmit={(val) => {
                onSearch(val)
                setMobileSearchOpen(false)
              }}
              placeholder="Tìm kiếm sách…"
            />
          </motion.div>
        )}
      </AnimatePresence>

      {/* 3. Mobile Off-Canvas Drawer with Backdrop */}
      {drawerOpen && (
        <div className="fixed inset-0 z-50 lg:hidden">
          {/* Backdrop */}
          <div
            className="fixed inset-0 bg-black/50 backdrop-blur-xs transition-opacity animate-in fade-in"
            onClick={() => setDrawerOpen(false)}
          />

          {/* Drawer Content */}
          <div className="safe-area-top fixed inset-y-0 right-0 flex w-full max-w-xs flex-col justify-between overflow-y-auto bg-background p-6 shadow-2xl transition-transform animate-in slide-in-from-right duration-300">
            <div className="space-y-6">
              <div className="flex items-center justify-between border-b pb-4">
                <AppLogo size="sm" showSubtitle={false} />
                <Button
                  variant="ghost"
                  size="icon"
                  className="rounded-full h-8 w-8"
                  onClick={() => setDrawerOpen(false)}
                >
                  <X className="h-4 w-4" />
                </Button>
              </div>

              {/* Mobile Search in Drawer */}
              <form
                onSubmit={(e) => {
                  e.preventDefault()
                  onSearch(search)
                }}
                className="relative"
              >
                <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
                <Input
                  value={search}
                  onChange={(e) => setSearch(e.target.value)}
                  placeholder="Tìm kiếm sách…"
                  className="pl-9 rounded-lg"
                />
              </form>

              {/* Navigation Menu Links */}
              <nav className="flex flex-col gap-1 text-sm font-medium">
                <Link
                  to="/"
                  className="flex items-center gap-3 rounded-lg px-3 py-2.5 text-muted-foreground hover:bg-muted hover:text-foreground"
                  onClick={() => setDrawerOpen(false)}
                >
                  <Home className="h-4 w-4" /> Trang chủ
                </Link>
                <Link
                  to="/books"
                  className="flex items-center gap-3 rounded-lg px-3 py-2.5 text-muted-foreground hover:bg-muted hover:text-foreground"
                  onClick={() => setDrawerOpen(false)}
                >
                  <Compass className="h-4 w-4" /> Kho sách
                </Link>

                {/* Danh mục sản phẩm (như mega-menu trên desktop) */}
                <div className="my-2 border-t pt-3">
                  <p className="px-3 pb-1.5 text-[11px] font-bold uppercase tracking-wider text-foreground">
                    Danh mục sản phẩm
                  </p>
                  <div className="space-y-0.5">
                    {parentCategories.slice(0, 8).map((category) => (
                      <Link
                        key={category.id}
                        to={`/books?categoryId=${category.id}`}
                        className="flex items-center gap-3 rounded-lg px-3 py-2 text-sm text-muted-foreground hover:bg-muted hover:text-foreground"
                        onClick={() => setDrawerOpen(false)}
                      >
                        <BookOpen className="h-4 w-4 shrink-0 text-primary" />
                        <span className="truncate">{category.name}</span>
                      </Link>
                    ))}
                  </div>
                </div>

                {/* Khách vãng lai: tra cứu đơn không cần tài khoản (không có mục
                    "Đơn hàng của tôi" như người đã đăng nhập) */}
                {!isAuthenticated && (
                  <Link
                    to="/orders/track"
                    className="flex items-center gap-3 rounded-lg px-3 py-2.5 text-muted-foreground hover:bg-muted hover:text-foreground"
                    onClick={() => setDrawerOpen(false)}
                  >
                    <PackageSearch className="h-4 w-4" /> Theo dõi đơn hàng
                  </Link>
                )}

                {isAuthenticated && (
                  <>
                    <div className="my-2 border-t pt-2" />
                    <Link
                      to="/wishlist"
                      className="flex items-center gap-3 rounded-lg px-3 py-2.5 text-muted-foreground hover:bg-muted hover:text-foreground"
                      onClick={() => setDrawerOpen(false)}
                    >
                      <Heart className="h-4 w-4" /> Sách yêu thích
                    </Link>
                    <Link
                      to="/vouchers"
                      className="flex items-center gap-3 rounded-lg px-3 py-2.5 text-muted-foreground hover:bg-muted hover:text-foreground"
                      onClick={() => setDrawerOpen(false)}
                    >
                      <TicketPercent className="h-4 w-4" /> Ví mã giảm giá
                    </Link>
                    <Link
                      to="/orders"
                      className="flex items-center gap-3 rounded-lg px-3 py-2.5 text-muted-foreground hover:bg-muted hover:text-foreground"
                      onClick={() => setDrawerOpen(false)}
                    >
                      <ShoppingCart className="h-4 w-4" /> Đơn hàng của tôi
                    </Link>
                    <Link
                      to="/profile"
                      className="flex items-center gap-3 rounded-lg px-3 py-2.5 text-muted-foreground hover:bg-muted hover:text-foreground"
                      onClick={() => setDrawerOpen(false)}
                    >
                      <User className="h-4 w-4" /> Hồ sơ cá nhân
                    </Link>
                    {isAdmin && (
                      <Link
                        to="/admin"
                        className="flex items-center gap-3 rounded-lg px-3 py-2.5 text-amber-600 dark:text-amber-400 hover:bg-amber-500/10 font-medium"
                        onClick={() => setDrawerOpen(false)}
                      >
                        <LayoutDashboard className="h-4 w-4" /> Trang quản trị
                      </Link>
                    )}
                  </>
                )}
              </nav>
            </div>

            {/* Drawer Bottom Actions */}
            <div className="border-t pt-4 space-y-3">
              {/* Nút đổi giao diện sáng/tối — trên header chỉ hiện từ sm trở lên */}
              <button
                type="button"
                className="flex w-full items-center justify-center gap-2 rounded-lg border border-border/80 px-3 py-2 text-xs font-medium text-muted-foreground transition-colors hover:bg-muted hover:text-foreground sm:hidden"
                onClick={toggleTheme}
              >
                {theme === 'dark' ? (
                  <>
                    <Sun className="h-4 w-4" />
                    <span>Giao diện sáng</span>
                  </>
                ) : (
                  <>
                    <Moon className="h-4 w-4" />
                    <span>Giao diện tối</span>
                  </>
                )}
              </button>

              {isAuthenticated ? (
                <div className="space-y-3">
                  <div className="flex items-center gap-2.5">
                    <UserAvatar
                      name={user?.fullName ?? 'Khách'}
                      avatarUrl={user?.avatarUrl}
                      size="sm"
                      showStatusDot={true}
                    />
                    <div className="min-w-0">
                      <p className="text-xs font-semibold text-foreground truncate">{user?.fullName}</p>
                      <p className="text-[10px] text-muted-foreground truncate">{user?.email}</p>
                    </div>
                  </div>
                  <Button
                    variant="outline"
                    className="w-full text-destructive hover:bg-destructive/10 hover:text-destructive"
                    onClick={onLogout}
                  >
                    <LogOut className="mr-2 h-4 w-4" /> Đăng xuất
                  </Button>
                </div>
              ) : (
                <div className="grid grid-cols-2 gap-2">
                  <Button
                    variant="outline"
                    onClick={() => {
                      setDrawerOpen(false)
                      navigate('/login')
                    }}
                  >
                    Đăng nhập
                  </Button>
                  <Button
                    onClick={() => {
                      setDrawerOpen(false)
                      navigate('/register')
                    }}
                  >
                    Đăng ký
                  </Button>
                </div>
              )}
            </div>
          </div>
        </div>
      )}

      {/* 4. Main Page Body (chừa khoảng padding-bottom trên mobile cho Bottom Bar) */}
      <main className="mx-auto w-full max-w-[1360px] flex-1 px-4 sm:px-6 py-6 pb-[calc(5rem+env(safe-area-inset-bottom,0px))] md:pb-8">
        <Outlet />
      </main>

      {/* 5. Mobile Bottom App Navigation Bar (< md) */}
      <nav className="fixed bottom-0 left-0 right-0 z-40 flex h-[calc(4rem+env(safe-area-inset-bottom,0px))] pb-[env(safe-area-inset-bottom,0px)] items-center justify-around border-t border-border/80 bg-background/95 px-2 backdrop-blur-md md:hidden shadow-lg">
        <NavLink
          to="/"
          end
          className={({ isActive }) =>
            cn(
              'flex flex-col items-center justify-center gap-1 text-[10px] font-medium transition-colors',
              isActive ? 'text-primary font-bold' : 'text-muted-foreground hover:text-foreground',
            )
          }
        >
          <Home className="h-5 w-5" />
          <span>Trang chủ</span>
        </NavLink>

        <NavLink
          to="/books"
          className={({ isActive }) =>
            cn(
              'flex flex-col items-center justify-center gap-1 text-[10px] font-medium transition-colors',
              isActive ? 'text-primary font-bold' : 'text-muted-foreground hover:text-foreground',
            )
          }
        >
          <Compass className="h-5 w-5" />
          <span>Kho sách</span>
        </NavLink>

        {/* Đơn hàng (đã đăng nhập) / Theo dõi đơn (khách vãng lai) — thay cho
            nút AI cũ; trợ lý AI giờ là bong bóng chat ở trang chủ & kho sách. */}
        <NavLink
          to={isAuthenticated ? '/orders' : '/orders/track'}
          className={({ isActive }) =>
            cn(
              'flex flex-col items-center justify-center gap-1 text-[10px] font-medium transition-colors',
              isActive ? 'text-primary font-bold' : 'text-muted-foreground hover:text-foreground',
            )
          }
        >
          <PackageSearch className="h-5 w-5" />
          <span>{isAuthenticated ? 'Đơn hàng' : 'Theo dõi'}</span>
        </NavLink>

        <button
          type="button"
          onClick={() => setCartDrawerOpen(true)}
          className={cn(
            'relative flex flex-col items-center justify-center gap-1 text-[10px] font-medium transition-colors',
            cartDrawerOpen ? 'text-primary font-bold' : 'text-muted-foreground hover:text-foreground',
          )}
        >
          <ShoppingCart className="h-5 w-5" />
          {cartCount > 0 && (
            <span className="absolute -top-1 right-2 flex h-3.5 min-w-3.5 items-center justify-center rounded-full bg-primary px-1 text-[9px] font-bold text-white">
              {cartCount}
            </span>
          )}
          <span>Giỏ hàng</span>
        </button>

        <NavLink
          to={isAuthenticated ? '/profile' : '/login'}
          className={({ isActive }) =>
            cn(
              'flex flex-col items-center justify-center gap-1 text-[10px] font-medium transition-colors',
              isActive ? 'text-primary font-bold' : 'text-muted-foreground hover:text-foreground',
            )
          }
        >
          <User className="h-5 w-5" />
          <span>Tài khoản</span>
        </NavLink>
      </nav>

      {/* 6. Footer kiểu retail: danh mục thật, hỗ trợ, chính sách, thanh toán */}
            <footer className="block border-t border-border/80 bg-muted/20 pb-24 text-muted-foreground md:pb-0">
        <div className="mx-auto max-w-[1360px] px-4 py-12 sm:px-6">
          <div className="grid grid-cols-2 gap-8 md:grid-cols-5">
            <div className="col-span-2 space-y-3 md:col-span-2 lg:col-span-2">
              <AppLogo size="sm" showSubtitle={false} />
              {settings?.footerText && (
                <p className="text-xs leading-relaxed max-w-sm">{settings.footerText}</p>
              )}
              <ul className="space-y-2 text-xs mt-4">
                {settings?.hotline && (
                  <li className="flex items-center gap-2">
                    <Phone className="h-3.5 w-3.5 shrink-0 text-primary" />
                    <span>{settings.hotline}</span>
                  </li>
                )}
                {settings?.email && (
                  <li className="flex items-center gap-2">
                    <Mail className="h-3.5 w-3.5 shrink-0 text-primary" />
                    <span>{settings.email}</span>
                  </li>
                )}
                {settings?.address && (
                  <li className="flex items-start gap-2">
                    <MapPin className="mt-0.5 h-3.5 w-3.5 shrink-0 text-primary" />
                    <span className="max-w-sm">{settings.address}</span>
                  </li>
                )}
              </ul>
            </div>

            <div className="space-y-3">
              <h5 className="text-xs font-bold uppercase tracking-wider text-foreground">
                Dịch vụ
              </h5>
              <ul className="space-y-2 text-xs">
                <li><Link to="/chinh-sach/dieu-khoan" className="transition-colors hover:text-primary">Điều khoản sử dụng</Link></li>
                <li><Link to="/chinh-sach/bao-mat-thong-tin" className="transition-colors hover:text-primary">Chính sách bảo mật thông tin cá nhân</Link></li>
                <li><Link to="/chinh-sach/bao-mat-thanh-toan" className="transition-colors hover:text-primary">Chính sách bảo mật thanh toán</Link></li>
                <li><Link to="/chinh-sach/gioi-thieu" className="transition-colors hover:text-primary">Giới thiệu Novera</Link></li>
                <li><Link to="/chinh-sach/he-thong-nha-sach" className="transition-colors hover:text-primary">Hệ thống nhà sách</Link></li>
              </ul>
            </div>

            <div className="space-y-3">
              <h5 className="text-xs font-bold uppercase tracking-wider text-foreground">
                Hỗ trợ
              </h5>
              <ul className="space-y-2 text-xs">
                <li><Link to="/chinh-sach/ho-tro" className="transition-colors hover:text-primary">Hỗ trợ khách hàng</Link></li>
                <li><Link to="/chinh-sach/doi-tra" className="transition-colors hover:text-primary">Chính sách đổi - trả - hoàn tiền</Link></li>
                <li><Link to="/chinh-sach/bao-hanh" className="transition-colors hover:text-primary">Chính sách bảo hành - bồi hoàn</Link></li>
                <li><Link to="/chinh-sach/van-chuyen" className="transition-colors hover:text-primary">Chính sách vận chuyển</Link></li>
                <li><Link to="/chinh-sach/khach-si" className="transition-colors hover:text-primary">Chính sách khách sỉ</Link></li>
              </ul>
            </div>

            <div className="space-y-3">
              <h5 className="text-xs font-bold uppercase tracking-wider text-foreground">
                Danh mục sách
              </h5>
              <ul className="space-y-2 text-xs">
                <li>
                  <Link to="/books" className="transition-colors hover:text-primary">
                    Tất cả sách
                  </Link>
                </li>
                {parentCategories.slice(0, 5).map((category) => (
                  <li key={category.id}>
                    <Link
                      to={`/books?categoryId=${category.id}`}
                      className="transition-colors hover:text-primary"
                    >
                      {category.name}
                    </Link>
                  </li>
                ))}
              </ul>
            </div>
          </div>
        </div>

        <div className="border-t border-border/60 bg-muted/30">
          <div className="mx-auto flex max-w-[1360px] flex-col items-center justify-between gap-4 px-4 py-4 text-[11px] sm:flex-row sm:px-6">
            <p className="text-center sm:text-left">
              &copy; {new Date().getFullYear()} Novera - Smart Book System. Bản quyền thuộc về Novera.
            </p>
            <div className="flex gap-4">
              <Link to="/chinh-sach/dieu-khoan" className="transition-colors hover:text-primary">
                Điều khoản
              </Link>
              <Link to="/chinh-sach/bao-mat-thong-tin" className="transition-colors hover:text-primary">
                Bảo mật
              </Link>
            </div>
          </div>
        </div>
      </footer>

      {/* Slide-over Cart Drawer */}
      <CartDrawer open={cartDrawerOpen} onClose={() => setCartDrawerOpen(false)} />
    </div>
  )
}

export { CustomerLayout as StorefrontLayout }
