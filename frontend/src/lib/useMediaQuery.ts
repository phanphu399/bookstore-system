import { useEffect, useState } from 'react'

/**
 * Theo dõi media query (responsive primitive) — phục vụ nav/sidebar/drawer
 * breakpoint-aware từ shared components. SSR-safe: khởi tạo `false`.
 */
export function useMediaQuery(query: string): boolean {
  // Đọc trạng thái match NGAY lần render đầu (không đợi effect): trước đây startsai=false
  // rồi effect mới sửa → trang dùng isDesktop fetch đủ 2 query (desktop + mobile) lần đầu.
  const [matches, setMatches] = useState(() =>
    typeof window !== 'undefined' && typeof window.matchMedia === 'function'
      ? window.matchMedia(query).matches
      : false,
  )

  useEffect(() => {
    if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') return

    const mediaQuery = window.matchMedia(query)
    setMatches(mediaQuery.matches)

    const onChange = (event: MediaQueryListEvent) => setMatches(event.matches)
    mediaQuery.addEventListener('change', onChange)
    return () => mediaQuery.removeEventListener('change', onChange)
  }, [query])

  return matches
}

/** Tiện ích breakpoint Tailwind: `>= md` (tablet trở lên). */
export function useIsDesktop(breakpoint: 'md' | 'lg' = 'md'): boolean {
  return useMediaQuery(`(min-width: ${breakpoint === 'md' ? '768px' : '1024px'})`)
}
