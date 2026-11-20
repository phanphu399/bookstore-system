import { cartApi } from '@/api/cart.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import type { QueryClient } from '@tanstack/react-query'
import type { CartResponse } from '@/types/commerce.ts'

/** Một dòng trong giỏ khách vãng lai — snapshot hiển thị tại thời điểm thêm. */
export interface GuestCartItem {
  bookId: string
  quantity: number
  title: string
  slug: string
  imageUrl: string | null
  price: number
  inStock: boolean
}

/** Cấu hình tối thiểu một cuốn sách để thêm vào giỏ khách (snapshot từ card/detail). */
export interface GuestCartBook {
  id: string
  title: string
  slug?: string | null
  imageUrl?: string | null
  price: number
  inStock?: boolean
}

const STORAGE_KEY = 'guest-cart-v1'
const MAX_QUANTITY = 999

function load(): GuestCartItem[] {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY)
    if (!raw) return []
    const parsed: unknown = JSON.parse(raw)
    if (!Array.isArray(parsed)) return []
    return parsed.filter(
      (item): item is GuestCartItem =>
        typeof item === 'object' &&
        item != null &&
        typeof (item as GuestCartItem).bookId === 'string' &&
        typeof (item as GuestCartItem).quantity === 'number',
    )
  } catch {
    return []
  }
}

let items: GuestCartItem[] = typeof window === 'undefined' ? [] : load()
const listeners = new Set<() => void>()

function commit(next: GuestCartItem[]) {
  items = next
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(items))
  } catch {
    // localStorage đầy/bị chặn — giỏ vẫn hoạt động trong phiên hiện tại.
  }
  listeners.forEach((listener) => listener())
}

/**
 * Giỏ hàng khách vãng lai lưu ở localStorage — thay cho giỏ server (chỉ có tài
 * khoản). Cùng giao diện đọc/ghi với giỏ server để UI dùng chung một adapter.
 */
export const guestCartStore = {
  subscribe(listener: () => void): () => void {
    listeners.add(listener)
    return () => listeners.delete(listener)
  },
  read(): GuestCartItem[] {
    return items
  },
  add(book: GuestCartBook, quantity = 1): void {
    const existing = items.find((item) => item.bookId === book.id)
    if (existing) {
      commit(
        items.map((item) =>
          item.bookId === book.id
            ? { ...item, quantity: Math.min(item.quantity + quantity, MAX_QUANTITY) }
            : item,
        ),
      )
      return
    }
    commit([
      ...items,
      {
        bookId: book.id,
        quantity: Math.min(Math.max(quantity, 1), MAX_QUANTITY),
        title: book.title,
        slug: book.slug ?? book.id,
        imageUrl: book.imageUrl ?? null,
        price: book.price,
        inStock: book.inStock ?? true,
      },
    ])
  },
  /** Cập nhật số lượng theo bookId — bằng 0 thì xoá dòng (giống server). */
  setQuantity(bookId: string, quantity: number): void {
    if (quantity <= 0) {
      commit(items.filter((item) => item.bookId !== bookId))
      return
    }
    commit(
      items.map((item) =>
        item.bookId === bookId
          ? { ...item, quantity: Math.min(quantity, MAX_QUANTITY) }
          : item,
      ),
    )
  },
  remove(bookId: string): void {
    commit(items.filter((item) => item.bookId !== bookId))
  },
  replaceAll(next: GuestCartItem[]): void {
    commit(next)
  },
  clear(): void {
    commit([])
  },
}

/**
 * Đọc giỏ khách như {@link CartResponse} của server — `cartItemId` lấy đúng
 * `bookId` để các stepper dùng chung một khoá, snapshot price/title hiển thị
 * được ngay không cần gọi API.
 */
export function guestCartToResponse(cartItems: GuestCartItem[]): CartResponse {
  const items = cartItems.map((item) => ({
    cartItemId: item.bookId,
    bookId: item.bookId,
    title: item.title,
    slug: item.slug,
    imageUrl: item.imageUrl,
    price: item.price,
    quantity: item.quantity,
    subtotal: item.price * item.quantity,
    inStock: item.inStock,
  }))
  return {
    id: 'guest',
    totalItems: cartItems.reduce((sum, item) => sum + item.quantity, 0),
    totalAmount: items.reduce((sum, item) => sum + item.subtotal, 0),
    updatedAt: new Date().toISOString(),
    items,
  }
}

/**
 * Gộp giỏ khách vào giỏ server sau khi đăng nhập — server cộng dồn theo từng
 * dòng (`POST /cart/items`), dòng nào lỗi (hết hàng/lỗi mạng) giữ lại trong
 * localStorage thay vì mất.
 */
export async function mergeGuestCartToServer(queryClient: QueryClient): Promise<void> {
  const pending = guestCartStore.read()
  if (pending.length === 0) return

  const failed: GuestCartItem[] = []
  for (const item of pending) {
    try {
      await cartApi.add({ bookId: item.bookId, quantity: item.quantity })
    } catch {
      failed.push(item)
    }
  }
  guestCartStore.replaceAll(failed)
  void queryClient.invalidateQueries({ queryKey: queryKeys.cart })
}
