/**
 * Đường dẫn từ trang quản trị sang cửa hàng.
 *
 * <p>Quy ước: chuyển sang cửa hàng bằng điều hướng trong tab (`<Link to=...>`),
 * không mở tab mới — nút Back của trình duyệt đưa admin về đúng màn hình đang
 * làm việc. Ngoài ra chỉ giữ MỘT điểm vào cho mỗi mục đích (mắt ở danh sách
 * sách, ngôi nhà ở header admin) để không phải bấm nhầm giữa nhiều nút giống nhau.
 */

/** Trang chủ cửa hàng. */
export const STOREFRONT_HOME = '/'

/**
 * Đường dẫn trang chi tiết cuốn sách trên cửa hàng.
 *
 * <p>Ưu tiên slug vì đó là URL đẹp và không đổi khi id đổi; sách cũ chưa có
 * slug thì lùi về id (route `/books/:idOrSlug` nhận cả hai).
 */
export function storefrontBookUrl(book: { slug?: string | null; id: string }): string {
  const slug = book.slug?.trim()
  return `/books/${slug || book.id}`
}
