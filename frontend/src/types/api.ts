/**
 * DTO chung tương ứng backend (docs: 07-api-design.md §9, 12-security.md §9).
 */
export interface ApiError {
  requestId: string
  /** ISO-8601 */
  timestamp: string
  status: number
  code: string
  message: string
  fieldErrors?: ApiFieldError[]
}

export interface ApiFieldError {
  field: string
  message: string
}

/** Response phân trang chuẩn của backend (docs/07 §9): items + page 1-based. */
export interface PageResponse<T> {
  items: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

/** Tham số phân trang dùng chung. */
export interface PageParams {
  page?: number
  size?: number
}
