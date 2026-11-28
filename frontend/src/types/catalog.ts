/** DTO catalog: book/category/author/publisher — khớp backend (docs/07 §3, §9). */
import type { PageParams } from '@/types/api.ts'

export type BookLevel = 'BEGINNER' | 'INTERMEDIATE' | 'ADVANCED' | 'ALL_LEVELS'
export type SyncStatus = 'PENDING' | 'PROCESSING' | 'COMPLETED' | 'FAILED'
export type BookSort = 'newest' | 'price_asc' | 'price_desc' | 'rating_desc' | 'sold_desc' | 'relevance'

export const BOOK_LEVELS: BookLevel[] = ['BEGINNER', 'INTERMEDIATE', 'ADVANCED', 'ALL_LEVELS']
export const SYNCS_STATUSES: SyncStatus[] = ['PENDING', 'PROCESSING', 'COMPLETED', 'FAILED']
export const BOOK_SORTS: { value: BookSort; label: string }[] = [
  { value: 'newest', label: 'Mới nhất' },
  { value: 'sold_desc', label: 'Bán chạy' },
  { value: 'price_asc', label: 'Giá tăng dần' },
  { value: 'price_desc', label: 'Giá giảm dần' },
  { value: 'rating_desc', label: 'Đánh giá cao' },
  { value: 'relevance', label: 'Liên quan nhất' },
]

export interface NamedRef {
  id: string
  name: string
}

export interface CategoryRef {
  id: string
  name: string
  slug: string
}

export interface AiMetadata {
  topics: string[]
  purposes: string[]
  targetReaders: string[]
  tags: string[]
}

export interface BookListResponse {
  id: string
  title: string
  slug: string
  imageUrl: string | null
  price: number
  quantity: number
  inStock: boolean
  level: BookLevel | null
  ratingAvg: number
  ratingCount: number
  publicationYear: number | null
  createdAt: string
  author: NamedRef | null
  publisher: NamedRef | null
  category: CategoryRef | null
  topics?: string[]
  targetReaders?: string[]
  /** Số bản đã bán — backend tổng hợp từ order_items của các đơn không huỷ. */
  soldCount: number
}

export interface BookSuggestResponse {
  term: string
  suggestions: BookSuggestion[]
}

export interface BookSuggestion {
  type: 'TOPIC' | 'BOOK'
  label: string
  value: string
  count: number | null
  bookId: string | null
  slug: string | null
  imageUrl: string | null
  price: number | null
  authorName: string | null
}

export interface BookDetailResponse extends BookListResponse {
  isbn: string | null
  description: string | null
  imagePublicId?: string | null
  ageRange: string | null
  aiMetadata: AiMetadata
  active: boolean
  syncStatus: SyncStatus
  updatedAt: string
}

export interface BookUpsertRequest {
  title: string
  isbn?: string | null
  description?: string | null
  imageUrl?: string | null
  imagePublicId?: string | null
  price: number
  quantity: number
  publicationYear?: number | null
  authorId?: string | null
  publisherId?: string | null
  categoryId?: string | null
  level?: BookLevel | null
  ageRange?: string | null
  topics?: string[]
  purposes?: string[]
  targetReaders?: string[]
  tags?: string[]
  active?: boolean
  slug?: string | null
}

export interface BookBrowseQuery extends PageParams {
  q?: string
  categoryId?: string
  authorId?: string
  publisherId?: string
  level?: BookLevel | ''
  topics?: string[]
  tags?: string[]
  minPrice?: number
  maxPrice?: number
  minRating?: number
  available?: boolean
  sort?: BookSort
}

export interface CategoryResponse {
  id: string
  name: string
  slug: string
  description: string | null
  parentId: string | null
}

export interface CategoryUpsertRequest {
  name: string
  description?: string | null
  parentId?: string | null
}

export interface AuthorResponse {
  id: string
  name: string
  bio: string | null
  country: string | null
  birthYear: number | null
  deathYear: number | null
  photoUrl: string | null
  website: string | null
}

export interface AuthorUpsertRequest {
  name: string
  bio?: string | null
  country?: string | null
  birthYear?: number | null
  deathYear?: number | null
  photoUrl?: string | null
  website?: string | null
}

export interface PublisherResponse {
  id: string
  name: string
  address: string | null
  website: string | null
  phone: string | null
  email: string | null
  description: string | null
  country: string | null
  logoUrl: string | null
  foundedYear: number | null
}

export interface PublisherUpsertRequest {
  name: string
  address?: string | null
  website?: string | null
  phone?: string | null
  email?: string | null
  description?: string | null
  country?: string | null
  logoUrl?: string | null
  foundedYear?: number | null
}

export interface CatalogNameQuery extends PageParams {
  query?: string
}

/** Nhập danh mục từ file (CSV/Excel/JSON) - `CatalogImportController`. */
export type ImportResource = 'books' | 'authors' | 'publishers' | 'categories'

/** Một lỗi của đúng một dòng trong file admin gửi lên. */
export interface ImportRowError {
  /** Số dòng trong file, tính cả dòng tiêu đề (tiêu đề = 1). */
  row: number
  /** null khi lỗi không gắn với cột cụ thể nào. */
  field: string | null
  message: string
}

/**
 * Kết quả một lần nhập. Backend luôn trả 200 kể cả khi có dòng lỗi; chỉ hỏng cả
 * file (sai định dạng, thiếu cột bắt buộc) mới trả 400.
 */
export interface ImportResultResponse {
  resource: string
  displayName: string
  totalRows: number
  imported: number
  /** `totalRows - imported`: gồm cả dòng trùng bị bỏ im lặng lẫn dòng sai. */
  skipped: number
  /** Các tác giả/NXB/danh mục được tự tạo để gắn cho dòng sách. */
  createdRelated: string[]
  errors: ImportRowError[]
}

/** Cột của file mẫu, dùng để hiển thị hướng dẫn và sinh file mẫu. */
export interface ImportColumnSpec {
  key: string
  label: string
  required: boolean
  /** Gợi ý giá trị mẫu, hiện trong file mẫu tải về. */
  sample?: string
}