import { memo, useId } from 'react'
import { cn } from '@/lib/utils.ts'

export interface AppLogoProps {
  variant?: 'header' | 'full' | 'icon' | 'app-icon' | 'monochrome'
  size?: 'xs' | 'sm' | 'md' | 'lg' | 'xl'
  showText?: boolean
  className?: string
  iconClassName?: string
  textClassName?: string
  showSubtitle?: boolean
  showBadge?: boolean
}

export function NoveraMark({
  className,
  isMonochrome = false,
}: {
  className?: string
  isMonochrome?: boolean
}) {
  const uid = useId().replace(/:/g, '');
  return (
    <div className={cn('relative flex items-center justify-center overflow-visible', className)}>
      {!isMonochrome && (
        <div className="absolute inset-0 bg-rose-500/25 blur-xl rounded-full scale-150 animate-pulse" />
      )}
      <svg
        viewBox="0 0 24 24"
        fill="none"
        xmlns="http://www.w3.org/2000/svg"
        className={cn('relative z-10 w-full h-full drop-shadow-md', isMonochrome ? 'text-current' : 'text-transparent')}
        aria-hidden="true"
      >
        {!isMonochrome && (
          <defs>
            <linearGradient id={`prism-top-${uid}`} x1="12" y1="2" x2="12" y2="10" gradientUnits="userSpaceOnUse">
              <stop stopColor="#fb7185" />
              <stop offset="1" stopColor="#e11d48" />
            </linearGradient>
            <linearGradient id={`prism-left-${uid}`} x1="2" y1="10" x2="12" y2="22" gradientUnits="userSpaceOnUse">
              <stop stopColor="#8b5cf6" />
              <stop offset="1" stopColor="#4338ca" />
            </linearGradient>
            <linearGradient id={`prism-right-${uid}`} x1="22" y1="10" x2="12" y2="22" gradientUnits="userSpaceOnUse">
              <stop stopColor="#e11d48" />
              <stop offset="1" stopColor="#881337" />
            </linearGradient>
            <linearGradient id={`prism-center-${uid}`} x1="12" y1="2" x2="12" y2="22" gradientUnits="userSpaceOnUse">
              <stop stopColor="#f43f5e" />
              <stop offset="1" stopColor="#6d28d9" />
            </linearGradient>
          </defs>
        )}
        
        {/* Diamond facets */}
        <path d="M12 2L2 10H22L12 2Z" fill={isMonochrome ? 'currentColor' : `url(#prism-top-${uid})`} stroke={isMonochrome ? 'currentColor' : 'rgba(255,255,255,0.4)'} strokeWidth="0.5" strokeLinejoin="round" />
        <path d="M2 10L12 22V10H2Z" fill={isMonochrome ? 'currentColor' : `url(#prism-left-${uid})`} stroke={isMonochrome ? 'currentColor' : 'rgba(255,255,255,0.2)'} strokeWidth="0.5" strokeLinejoin="round" opacity={isMonochrome ? 0.7 : 1} />
        <path d="M22 10L12 22V10H22Z" fill={isMonochrome ? 'currentColor' : `url(#prism-right-${uid})`} stroke={isMonochrome ? 'currentColor' : 'rgba(255,255,255,0.2)'} strokeWidth="0.5" strokeLinejoin="round" opacity={isMonochrome ? 0.9 : 1} />
        <path d="M7 10L12 22L17 10H7Z" fill={isMonochrome ? 'currentColor' : `url(#prism-center-${uid})`} opacity="0.8" />
        <path d="M12 2L7 10H17L12 2Z" fill="#ffffff" opacity={isMonochrome ? 0 : 0.3} />
      </svg>
      {/* Hiệu ứng tia sáng lướt qua */}
      {!isMonochrome && (
        <div className="absolute inset-0 z-20 bg-[linear-gradient(110deg,transparent_25%,rgba(255,255,255,0.7)_50%,transparent_75%)] w-[200%] animate-shine pointer-events-none mix-blend-overlay rounded-full" />
      )}
    </div>
  )
}

export const AppLogo = memo(function AppLogo({
  variant = 'header',
  size = 'md',
  showText,
  className,
  iconClassName,
  textClassName,
  showSubtitle = false,
}: AppLogoProps) {
  const shouldShowText = showText !== undefined ? showText : variant !== 'icon'

  const rawIconSizeClasses = {
    xs: 'h-5 w-5',
    sm: 'h-6 w-6',
    md: 'h-8 w-8',
    lg: 'h-10 w-10',
    xl: 'h-12 w-12',
  }[size]

  const appIconSizeClasses = {
    xs: 'h-6 w-6 rounded-lg p-1',
    sm: 'h-7 w-7 rounded-lg p-1',
    md: 'h-9 w-9 rounded-xl p-1.5',
    lg: 'h-11 w-11 rounded-2xl p-2',
    xl: 'h-14 w-14 rounded-2xl p-2.5',
  }[size]

  const titleSizeClasses = {
    xs: 'text-xs',
    sm: 'text-sm',
    md: 'text-lg font-extrabold',
    lg: 'text-2xl font-extrabold',
    xl: 'text-3xl font-black',
  }[size]

  const isMonochrome = variant === 'monochrome'

  return (
    <div className={cn('inline-flex shrink-0 items-center gap-2.5 group select-none', className)}>
      {variant === 'app-icon' ? (
        <div
          className={cn(
            'relative flex shrink-0 items-center justify-center bg-slate-900 border border-slate-800 shadow-md transition-all duration-300 group-hover:scale-105 overflow-hidden',
            appIconSizeClasses,
            iconClassName,
          )}
        >
          <div className="absolute top-0 inset-x-0 h-1/2 bg-gradient-to-b from-white/10 to-transparent pointer-events-none" />
          <NoveraMark className="h-full w-full" isMonochrome={true} />
        </div>
      ) : (
        <div
          className={cn(
            'flex items-center justify-center shrink-0 transition-transform duration-300 group-hover:scale-110',
            rawIconSizeClasses,
            iconClassName,
          )}
        >
          <NoveraMark
            className="h-full w-full"
            isMonochrome={isMonochrome}
          />
        </div>
      )}

      {shouldShowText && (
        <div className={cn('flex flex-col justify-center leading-none', textClassName)}>
          <div className="flex items-center leading-none">
            <span
              className={cn(
                'font-black tracking-tight font-sans transition-all flex items-center uppercase',
                titleSizeClasses,
                isMonochrome
                  ? 'text-foreground'
                  : 'bg-clip-text text-transparent bg-gradient-to-r from-rose-600 via-indigo-600 to-violet-600 animate-gradient-x drop-shadow-sm'
              )}
            >
              NOVERA
            </span>
          </div>

          {showSubtitle && (
            <span className="text-[10px] text-slate-500 dark:text-slate-400 font-bold tracking-widest uppercase mt-1">
              New Era Books
            </span>
          )}
        </div>
      )}
    </div>
  )
})
