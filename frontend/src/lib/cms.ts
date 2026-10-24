import {
  BadgePercent,
  BookOpen,
  Flame,
  GraduationCap,
  Layers,
  LayoutGrid,
  Sparkles,
  Sprout,
  Star,
  Trophy,
  type LucideIcon,
} from 'lucide-react'
import type { BookBrowseQuery } from '@/types/catalog.ts'

/**
 * Bản đồ icon mà admin chọn qua `icon_key` trên khối trang chủ. Thiếu/không khớp
 * thì rơi về `BookOpen` — không dựng icon ngẫu nhiên trong code nữa.
 */
const ICONS: Record<string, LucideIcon> = {
  BookOpen,
  Sparkles,
  Star,
  BadgePercent,
  Flame,
  Layers,
  LayoutGrid,
  Sprout,
  Trophy,
  GraduationCap,
}

export function resolveIcon(iconKey?: string | null): LucideIcon {
  return (iconKey && ICONS[iconKey]) || BookOpen
}

const SORTS: BookBrowseQuery['sort'][] = [
  'newest',
  'sold_desc',
  'rating_desc',
  'price_asc',
  'price_desc',
]

/**
 * Đọc `query_config` (JSON tự do do admin lưu) thành tham số browse an toàn.
 * Bỏ qua khóa/giá trị không hợp lệ để không làm hỏng trang chủ.
 */
export function parseBrowseQuery(
  config: unknown,
  fallback: BookBrowseQuery,
): BookBrowseQuery {
  if (!config || typeof config !== 'object') return fallback
  const raw = config as Record<string, unknown>
  const query: BookBrowseQuery = { ...fallback }
  if (typeof raw.page === 'number') query.page = raw.page
  if (typeof raw.size === 'number') query.size = raw.size
  if (typeof raw.available === 'boolean') query.available = raw.available
  if (typeof raw.categoryId === 'number' || typeof raw.categoryId === 'string') {
    query.categoryId = String(raw.categoryId)
  }
  if (typeof raw.q === 'string') query.q = raw.q
  if (typeof raw.sort === 'string' && (SORTS as string[]).includes(raw.sort)) {
    query.sort = raw.sort as BookBrowseQuery['sort']
  }
  return query
}