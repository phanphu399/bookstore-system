import { useEffect, useState } from 'react'
import { BookOpen } from 'lucide-react'
import type { ReactNode } from 'react'
import { optimizeCloudinaryUrl } from '@/lib/cloudinary.ts'
import { cn } from '@/lib/utils.ts'

export interface ImageWithFallbackProps {
  src?: string | null
  alt: string
  /** Áp dụng lên <img> — giữ class gốc từ call-site (h-full w-full object-cover v.v.). */
  className?: string
  /** Nội dung placeholder tùy biến (mặc định: icon BookOpen). */
  fallback?: ReactNode
  /** Chiều rộng tối đa khi tối ưu ảnh Cloudinary (`c_limit,w_<width>`). Mặc định 400. */
  width?: number
}

/**
 * Ảnh bìa có fallback khi: thiếu src, tải fail (onError), hoặc URL chết.
 * Tự động tối ưu URL Cloudinary (`f_auto,q_auto,c_limit,w_<width>`).
 */
export function ImageWithFallback({
  src,
  alt,
  className,
  fallback,
  width = 400,
}: ImageWithFallbackProps) {
  const [failed, setFailed] = useState(false)
  const resolvedSrc = optimizeCloudinaryUrl(src, width)

  useEffect(() => {
    setFailed(false)
  }, [resolvedSrc])

  const showFallback = !resolvedSrc || failed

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
      src={resolvedSrc}
      alt={alt}
      loading="lazy"
      referrerPolicy="no-referrer"
      onError={() => setFailed(true)}
      className={cn('h-full w-full object-cover', className)}
    />
  )
}