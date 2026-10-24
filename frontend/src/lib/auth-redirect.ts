import type { UserResponse } from '@/types/auth.ts'

/**
 * Đích đến sau khi đăng nhập.
 *
 * <p>Admin đăng nhập mặc định vào thẳng dashboard `/admin`: vào trang bán hàng
 * thì phải bấm thêm một lần mới ra được, mà mục đích của tài khoản admin vốn
 * không phải là chỉ bán sách. Còn nếu trước đó admin bị đẩy ra `/login` từ một
 * trang quản trị cụ thể (`from = /admin/orders`) thì vẫn phải quay lại đúng
 * trang đó — không ghi đè ý định ban đầu của người dùng.
 */
export const ADMIN_HOME = '/admin'
const SHOP_HOME = '/'

export function isAdminUser(user: Pick<UserResponse, 'roles'> | null | undefined): boolean {
  return user?.roles.includes('ADMIN') ?? false
}

export function homeAfterLogin(
  user: Pick<UserResponse, 'roles'> | null | undefined,
  /** Đường dẫn hệ thống gửi kèm qua `state.from` khi bị chặn đăng nhập. */
  from?: string,
): string {
  const target = from?.trim()
  if (target && target !== SHOP_HOME && target !== '/login') {
    return target
  }
  return isAdminUser(user) ? ADMIN_HOME : SHOP_HOME
}
