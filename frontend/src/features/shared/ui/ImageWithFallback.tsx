import { useState } from 'react'
import { BookOpen } from 'lucide-react'
import type { ReactNode } from 'react'
import { cn } from '@/lib/utils.ts'

export interface ImageWithFallbackProps {
  src?: string | null
  alt: string
  /** Áp dụng lên <img> — giữ class gốc từ call-site (h-full w-full object-cover v.v.). */
  className?: string
  /** Nội dung placeholder tùy biến (mặc định: icon BookOpen). */
  fallback?: ReactNode
}

/**
 * Ảnh bìa có fallback khi: thiếu src, tải fail (onError), hoặc URL chết.
 * Bảo toàn: src/alt/class/dimensions từ call-site (wrapper bên ngoài giữ kích thước),
 * business logic. Mới: xử lý ảnh lỗi -> placeholder muted (8.5A, docs/phase8.5-ui-data-plan.md).
 */
export function ImageWithFallback({ src, alt, className, fallback }: ImageWithFallbackProps) {
  const [failed, setFailed] = useState(false)
  const showFallback = !src || failed

  if (showFallback) {
    return (
      <div
        role="img"
        aria-label={alt}
        className="flex h-full w-full items-center justify-center bg-muted text-muted-foreground"
      >
        {fallback ?? <BookOpen className="h-6 w-6" aria-hidden="true" />}
      </div>
    )
  }

  return (
    <img
      src={src}
      alt={alt}
      loading="lazy"
      referrerPolicy="no-referrer"
      onError={() => setFailed(true)}
      className={cn('h-full w-full object-cover', className)}
    />
  )
}