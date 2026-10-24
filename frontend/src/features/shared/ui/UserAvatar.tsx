import { useState, useEffect } from 'react'
import { getGeneratedAvatarUrl } from '@/lib/avatar.ts'
import { cn } from '@/lib/utils.ts'

export interface UserAvatarProps {
  name: string
  avatarUrl?: string | null
  gender?: 'MALE' | 'FEMALE' | 'OTHER' | string | null
  seed?: string
  size?: 'xs' | 'sm' | 'md' | 'lg' | 'xl'
  className?: string
  showStatusDot?: boolean // Hiển thị chấm xanh online cho Admin/User
}

const SIZE_MAP: Record<NonNullable<UserAvatarProps['size']>, string> = {
  xs: 'h-6 w-6 text-[10px]',
  sm: 'h-8 w-8 text-xs',
  md: 'h-10 w-10 text-sm',
  lg: 'h-12 w-12 text-base',
  xl: 'h-20 w-20 text-2xl',
}

const DOT_SIZE_MAP: Record<NonNullable<UserAvatarProps['size']>, string> = {
  xs: 'h-1.5 w-1.5 ring-1',
  sm: 'h-2 w-2 ring-1.5',
  md: 'h-2.5 w-2.5 ring-2',
  lg: 'h-3 w-3 ring-2',
  xl: 'h-4 w-4 ring-[3px]',
}

/**
 * Component hiển thị Avatar người dùng:
 * - Ưu tiên custom avatarUrl nếu có
 * - Tự động sinh avatar DiceBear 'personas' phân tách theo giới tính (Nam / Nữ / Khác)
 * - Tự động fallback sang chữ cái đầu (Initials) với nền gradient nếu offline/lỗi mạng
 * - Hỗ trợ chấm xanh trạng thái online (`showStatusDot`)
 */
export function UserAvatar({
  name,
  avatarUrl,
  gender,
  seed,
  size = 'md',
  className,
  showStatusDot = false,
}: UserAvatarProps) {
  const generatedUrl = getGeneratedAvatarUrl(seed || name, gender)
  const initialUrl = avatarUrl && avatarUrl.trim() ? avatarUrl.trim() : generatedUrl

  const [currentSrc, setCurrentSrc] = useState(initialUrl)
  const [hasError, setHasError] = useState(false)

  // Reset khi props thay đổi
  useEffect(() => {
    const nextUrl = avatarUrl && avatarUrl.trim() ? avatarUrl.trim() : generatedUrl
    setCurrentSrc(nextUrl)
    setHasError(false)
  }, [avatarUrl, name, gender, seed, generatedUrl])

  const handleError = () => {
    // Nếu custom avatarUrl bị lỗi tải -> fallback về avatar sinh bởi DiceBear
    if (avatarUrl && currentSrc === avatarUrl.trim()) {
      setCurrentSrc(generatedUrl)
    } else {
      // Nếu avatar sinh cũng lỗi -> fallback về chữ cái đầu
      setHasError(true)
    }
  }

  const initial = name ? name.trim().charAt(0).toUpperCase() : 'U'

  return (
    <div
      className={cn(
        'relative inline-flex shrink-0 select-none items-center justify-center',
        SIZE_MAP[size],
        className,
      )}
    >
      <div className="relative h-full w-full overflow-hidden rounded-full border border-border/60 bg-muted/40 shadow-2xs">
        {hasError ? (
          <div className="flex h-full w-full items-center justify-center font-bold bg-gradient-to-tr from-primary to-indigo-600 text-white">
            {initial}
          </div>
        ) : (
          <img
            src={currentSrc}
            alt={name || 'Avatar'}
            loading="lazy"
            decoding="async"
            referrerPolicy="no-referrer"
            onError={handleError}
            className="h-full w-full rounded-full object-cover"
          />
        )}
      </div>

      {showStatusDot && (
        <span
          className={cn(
            'absolute bottom-0 right-0 rounded-full bg-emerald-500 ring-background',
            DOT_SIZE_MAP[size],
          )}
          aria-label="Đang trực tuyến"
          title="Đang trực tuyến"
        />
      )}
    </div>
  )
}
