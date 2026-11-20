import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { favoritesApi } from '@/api/favorites.ts'
import { errorMessage } from '@/api/client.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { useAuth } from '@/app/hooks/useAuth.ts'
import { useToast } from '@/app/hooks/useToast.ts'

export function useFavorites() {
  const { isAuthenticated } = useAuth()
  const queryClient = useQueryClient()
  const toast = useToast()

  const query = useQuery({
    queryKey: queryKeys.favorites,
    queryFn: favoritesApi.list,
    enabled: isAuthenticated,
  })

  const items = isAuthenticated ? (query.data ?? []) : []
  const favoriteIds = new Set(items.map((item) => item.bookId))
  const count = items.length

  const isFavorite = (bookId: string | undefined) =>
    bookId ? favoriteIds.has(bookId) : false

  const toggleMutation = useMutation({
    mutationFn: (bookId: string) =>
      isFavorite(bookId) ? favoritesApi.remove(bookId) : favoritesApi.add(bookId),
  })

  const toggle = async (bookId: string) => {
    const removing = isFavorite(bookId)
    try {
      await toggleMutation.mutateAsync(bookId)
      toast.success(removing ? 'Đã xoá khỏi danh sách yêu thích' : 'Đã thêm vào danh sách yêu thích')
      void queryClient.invalidateQueries({ queryKey: queryKeys.favorites })
    } catch (error) {
      toast.error('Không thể cập nhật yêu thích', errorMessage(error))
    }
  }

  const isToggling = (bookId: string | undefined) =>
    bookId === toggleMutation.variables && toggleMutation.isPending

  return {
    items,
    count,
    isFavorite,
    isLoading: query.isLoading,
    toggle,
    isToggling,
  }
}