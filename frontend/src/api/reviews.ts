import { http } from '@/api/client.ts'
import { cleanParams } from '@/lib/params.ts'
import type { PageResponse } from '@/types/api.ts'
import type {
  ReviewHelpfulResponse,
  ReviewRequest,
  ReviewResponse,
  ReviewSummaryResponse,
} from '@/types/commerce.ts'

export interface ReviewEligibilityResponse {
  canReview: boolean
  hasPurchased: boolean
  hasReviewed: boolean
  isAdmin: boolean
  message: string
  myReview?: ReviewResponse | null
}

/** Đánh giá (docs/07 §4.4). */
export const reviewsApi = {
  async eligibility(bookId: string): Promise<ReviewEligibilityResponse> {
    const { data } = await http.get<ReviewEligibilityResponse>(`/books/${bookId}/reviews/eligibility`)
    return data
  },

  async byBook(
    bookId: string,
    params: { page?: number; size?: number; rating?: number } = {},
  ): Promise<PageResponse<ReviewResponse>> {
    const { data } = await http.get<PageResponse<ReviewResponse>>(`/books/${bookId}/reviews`, {
      params: cleanParams(params),
    })
    return data
  },

  async summary(bookId: string): Promise<ReviewSummaryResponse> {
    const { data } = await http.get<ReviewSummaryResponse>(`/books/${bookId}/reviews/summary`)
    return data
  },

  /** Bình chọn "Hữu ích" (toggle) cho một đánh giá. */
  async helpful(reviewId: string): Promise<ReviewHelpfulResponse> {
    const { data } = await http.post<ReviewHelpfulResponse>(`/reviews/${reviewId}/helpful`)
    return data
  },

  async create(bookId: string, payload: ReviewRequest): Promise<ReviewResponse> {
    const { data } = await http.post<ReviewResponse>(`/books/${bookId}/reviews`, payload)
    return data
  },

  async latest(limit = 4): Promise<ReviewResponse[]> {
    const { data } = await http.get<ReviewResponse[]>('/reviews/latest', {
      params: { limit },
    })
    return data
  },

  async remove(reviewId: string): Promise<void> {
    await http.delete(`/reviews/${reviewId}`)
  },
}
