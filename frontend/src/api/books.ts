import { http } from '@/api/client.ts'
import { cleanParams } from '@/lib/params.ts'
import type { PageResponse } from '@/types/api.ts'
import type {
  BookBrowseQuery,
  BookDetailResponse,
  BookListResponse,
  BookSuggestResponse,
  BookUpsertRequest,
} from '@/types/catalog.ts'

/** Sách (docs/07 §3). */
export const booksApi = {
  async browse(query: BookBrowseQuery = {}): Promise<PageResponse<BookListResponse>> {
    const params = cleanParams(query)
    const { data } = await http.get<PageResponse<BookListResponse>>('/books', { params })
    return data
  },

  async suggest(term: string, limit = 8): Promise<BookSuggestResponse> {
    const { data } = await http.get<BookSuggestResponse>('/books/suggest', {
      params: { term, limit },
    })
    return data
  },

  async detail(idOrSlug: string): Promise<BookDetailResponse> {
    const { data } = await http.get<BookDetailResponse>(`/books/${encodeURIComponent(idOrSlug)}`)
    return data
  },

  async related(id: string): Promise<BookListResponse[]> {
    const { data } = await http.get<BookListResponse[]>(`/books/${id}/related`)
    return data
  },

  async create(payload: BookUpsertRequest): Promise<BookDetailResponse> {
    const { data } = await http.post<BookDetailResponse>('/books', payload)
    return data
  },

  async update(id: string, payload: BookUpsertRequest): Promise<BookDetailResponse> {
    const { data } = await http.put<BookDetailResponse>(`/books/${id}`, payload)
    return data
  },

  async remove(id: string): Promise<void> {
    await http.delete(`/books/${id}`)
  },

  async reindex(id: string): Promise<void> {
    await http.patch(`/books/${id}/reindex`)
  },

  /**
   * Re-index vector theo lô. Mặc định chỉ chạy những cuốn chưa có vector;
   * `force = true` chạy lại toàn bộ catalog (mỗi cuốn đều tốn một lượt embedding).
   */
  async reindexBatch(force = false): Promise<ReindexStatusResponse> {
    const { data } = await http.post<ReindexStatusResponse>(
      `/books/reindex-fast${force ? '?force=true' : ''}`,
    )
    return data
  },

  async getReindexStatus(): Promise<ReindexStatusResponse> {
    const { data } = await http.get<ReindexStatusResponse>('/books/reindex-status')
    return data
  },

  /** Số sách mới chưa có vector, để đề xuất re-index đúng phần cần thiết. */
  async getReindexPending(): Promise<ReindexPendingResponse> {
    const { data } = await http.get<ReindexPendingResponse>('/books/reindex-pending')
    return data
  },
}

export interface ReindexStatusResponse {
  running: boolean
  status: string
  total: number
  processed: number
  percent: number
  lastError?: string
  message?: string
}

export interface ReindexPendingResponse {
  /** Số sách đang bán nhưng chưa có vector (mới thêm, index lỗi hoặc đang chờ). */
  pending: number
  /** Tổng số sách đủ điều kiện index, để so sánh xem pending có đáng kể không. */
  eligible: number
  hasPending: boolean
}
