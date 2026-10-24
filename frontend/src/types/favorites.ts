import type { BookListResponse } from '@/types/catalog.ts'

export interface FavoriteResponse {
  bookId: string
  book: BookListResponse
  favoritedAt: string
}

export interface FavoriteStatusResponse {
  favorited: boolean
  count: number
}

export interface FavoriteCountResponse {
  count: number
}