import { http } from '@/api/client.ts'
import type {
  FavoriteCountResponse,
  FavoriteResponse,
  FavoriteStatusResponse,
} from '@/types/favorites.ts'

export const favoritesApi = {
  async list(): Promise<FavoriteResponse[]> {
    const { data } = await http.get<FavoriteResponse[]>('/me/favorites')
    return data
  },
  async count(): Promise<number> {
    const { data } = await http.get<FavoriteCountResponse>('/me/favorites/count')
    return data.count
  },
  async add(bookId: string): Promise<FavoriteStatusResponse> {
    const { data } = await http.post<FavoriteStatusResponse>(`/me/favorites/${bookId}`)
    return data
  },
  async remove(bookId: string): Promise<FavoriteStatusResponse> {
    const { data } = await http.delete<FavoriteStatusResponse>(`/me/favorites/${bookId}`)
    return data
  },
}