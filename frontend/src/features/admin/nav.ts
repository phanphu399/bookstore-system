import {
  BarChart3,
  BookOpen,
  Building2,
  LayoutDashboard,
  LayoutTemplate,
  Mail,
  PenLine,
  Percent,
  PlusCircle,
  ScrollText,
  ShoppingBag,
  Tags,
  Users,
  Bot,
} from 'lucide-react'

export interface AdminNavItem {
  to: string
  label: string
  icon: typeof LayoutDashboard
  end?: boolean
  /** Hành động đặc thù — chỉ hiện trong Ctrl+K, không nằm ở sidebar. */
  action?: boolean
}

export interface AdminNavGroup {
  title: string
  items: AdminNavItem[]
}

/** Trang chủ admin — đứng độc lập phía trên các nhóm (mẫu SaaS chuẩn). */
export const ADMIN_HOME: AdminNavItem = {
  to: '/admin',
  label: 'Bảng điều khiển',
  icon: LayoutDashboard,
  end: true,
}

/**
 * Menu admin — NGUỒN DUY NHẤT cho sidebar, mobile drawer và command palette.
 * Gom theo 4 miền trách nhiệm; mỗi mục dùng đúng 1 nhãn ở mọi nơi (sidebar,
 * breadcrumb topbar, trang, Ctrl+K) để không còn lệch tên trang.
 */
export const ADMIN_NAV_GROUPS: AdminNavGroup[] = [
  {
    title: 'VẬN HÀNH',
    items: [
      { to: '/admin/orders', label: 'Đơn hàng', icon: ShoppingBag },
      { to: '/admin/vouchers', label: 'Mã giảm giá', icon: Percent },
      { to: '/admin/reports', label: 'Báo cáo', icon: BarChart3 },
    ],
  },
  {
    title: 'KHO SÁCH',
    items: [
      { to: '/admin/books', label: 'Kho sách', icon: BookOpen, end: true },
      { to: '/admin/categories', label: 'Danh mục', icon: Tags },
      { to: '/admin/authors', label: 'Tác giả', icon: PenLine },
      { to: '/admin/publishers', label: 'Nhà xuất bản', icon: Building2 },
    ],
  },
  {
    title: 'NỘI DUNG',
    items: [
      { to: '/admin/storefront', label: 'Giao diện & nội dung', icon: LayoutTemplate },
      { to: '/admin/email-templates', label: 'Template email', icon: Mail },
    ],
  },
  {
    title: 'HỆ THỐNG',
    items: [
      { to: '/admin/users', label: 'Người dùng', icon: Users },
      { to: '/admin/audit-logs', label: 'Nhật ký hoạt động', icon: ScrollText },
      { to: '/admin/ai', label: 'Quản lý AI', icon: Bot },
    ],
  },
]

/** Hành động thêm vào palette (Ctrl+K) nhưng không nằm trong sidebar. */
export const ADMIN_QUICK_ACTIONS: AdminNavItem[] = [
  { to: '/admin/books?compose=new', label: 'Thêm sách mới', icon: PlusCircle, action: true },
]

/** Toàn bộ trang admin (sidebar + hành động palette) — dùng cho breadcrumb/tiêu đề. */
export const ADMIN_NAV_ITEMS: AdminNavItem[] = [
  ADMIN_HOME,
  ...ADMIN_NAV_GROUPS.flatMap((group) => group.items),
]

/** Khớp pathname admin với mục menu (end = khớp tuyệt đối, còn lại prefix). */
export function findAdminNavItem(pathname: string): AdminNavItem | undefined {
  return ADMIN_NAV_ITEMS.find((item) =>
    item.end ? pathname === item.to : pathname.startsWith(item.to),
  )
}

export function adminPageTitle(pathname: string): string {
  return findAdminNavItem(pathname)?.label ?? 'Trang quản trị'
}

const ROLE_LABELS: Record<string, string> = {
  ADMIN: 'Quản trị viên',
  ROLE_ADMIN: 'Quản trị viên',
  STAFF: 'Nhân viên',
  ROLE_STAFF: 'Nhân viên',
  CUSTOMER: 'Khách hàng',
  ROLE_CUSTOMER: 'Khách hàng',
}

/** Dịch mã vai trò backend sang tiếng Việt cho shell (tránh lộ enum trong UI). */
export function adminRoleLabel(role?: string | null): string {
  if (!role) return 'Quản trị viên'
  return ROLE_LABELS[role] ?? role
}
