import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { cartApi } from '@/api/cart.ts'
import { errorMessage } from '@/api/client.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { useAuth } from '@/app/hooks/useAuth.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import {
  guestCartStore,
  guestCartToResponse,
  type GuestCartItem,
} from '@/features/cart/guest-cart.ts'
import { useSyncExternalStore } from 'react'
import type { CartResponse } from '@/types/commerce.ts'

/** Theo dõi giỏ khách localStorage — re-render khi store phát thay đổi. */
export function useGuestCart(): GuestCartItem[] {
  return useSyncExternalStore(
    guestCartStore.subscribe,
    guestCartStore.read,
    guestCartStore.read,
  )
}

interface CartViewOptions {
  /** Tắt fetch giỏ server khi không cần (vd: checkout mua ngay). */
  enabled?: boolean
}

interface CartView {
  data: CartResponse | undefined
  isLoading: boolean
  isError: boolean
  error: unknown
  refetch: () => void
  isGuest: boolean
}

/**
 * Nguồn giỏ hàng duy nhất cho UI: đã đăng nhập → giỏ server; khách vãng lai →
 * adapter từ localStorage. Cùng shape `CartResponse` nên các trang giỏ/ drawer
 * / checkout dùng chung.
 */
export function useCartView(options: CartViewOptions = {}): CartView {
  const { enabled = true } = options
  const { isAuthenticated } = useAuth()
  const guestItems = useGuestCart()

  const query = useQuery({
    queryKey: queryKeys.cart,
    queryFn: cartApi.get,
    enabled: isAuthenticated && enabled,
  })

  if (!isAuthenticated) {
    return {
      data: guestCartToResponse(guestItems),
      isLoading: false,
      isError: false,
      error: null,
      refetch: () => undefined,
      isGuest: true,
    }
  }
  return {
    data: query.data,
    isLoading: query.isLoading,
    isError: query.isError,
    error: query.error,
    refetch: () => void query.refetch(),
    isGuest: false,
  }
}

/**
 * Tăng/giảm/xoá dòng giỏ — tự chọn server (đã đăng nhập) hoặc localStorage
 * (khách). `itemId` chính là `bookId` ở cả hai nguồn.
 */
export function useCartMutations() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const { isAuthenticated } = useAuth()

  const invalidate = () => void queryClient.invalidateQueries({ queryKey: queryKeys.cart })

  const update = useMutation({
    mutationFn: async ({ itemId, quantity }: { itemId: string; quantity: number }) => {
      if (isAuthenticated) {
        await cartApi.update(itemId, { quantity })
      } else {
        guestCartStore.setQuantity(itemId, quantity)
      }
    },
    onSuccess: invalidate,
    onError: (error) => toast.error('Không thể cập nhật số lượng', errorMessage(error)),
  })

  const remove = useMutation({
    mutationFn: async (itemId: string) => {
      if (isAuthenticated) {
        await cartApi.remove(itemId)
      } else {
        guestCartStore.remove(itemId)
      }
    },
    onSuccess: () => {
      toast.success('Đã xoá cuốn sách khỏi giỏ')
      invalidate()
    },
    onError: (error) => toast.error('Không thể xoá sản phẩm', errorMessage(error)),
  })

  return { update, remove }
}
