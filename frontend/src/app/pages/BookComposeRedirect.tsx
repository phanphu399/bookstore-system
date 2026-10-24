import { Navigate, useParams } from 'react-router-dom'

/**
 * `/admin/books/:id/edit` (đường dẫn cũ) → mở popup sửa sách đè lên danh sách
 * (`/admin/books?compose=<id>`).
 *
 * <p>Giữ nguyên đường dẫn cũ để link đã lưu, bookmark và phím tắt cũ vẫn chạy
 * được, nhưng người dùng không còn rời khỏi danh sách nữa.
 */
export function BookComposeRedirect() {
  const { id } = useParams()
  return <Navigate to={`/admin/books?compose=${encodeURIComponent(id ?? '')}`} replace />
}
