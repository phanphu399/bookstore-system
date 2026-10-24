import { useEffect, useState } from 'react'

/**
 * Hook debounce: trì hoãn cập nhật giá trị cho đến khi không có thay đổi trong `delay` ms.
 * Dùng để tránh gọi API quá nhiều lần khi người dùng đang gõ.
 */
export function useDebounce<T>(value: T, delay: number = 400): T {
  const [debounced, setDebounced] = useState(value)
  useEffect(() => {
    const handler = setTimeout(() => setDebounced(value), delay)
    return () => clearTimeout(handler)
  }, [value, delay])
  return debounced
}
