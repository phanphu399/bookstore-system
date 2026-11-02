import { Link } from 'react-router-dom'
import { ChevronRight, Home } from 'lucide-react'
import { cn } from '@/lib/utils.ts'

export interface BreadcrumbItem {
  label: string
  to?: string
}

export interface BreadcrumbsProps {
  items: BreadcrumbItem[]
  className?: string
}

/** Breadcrumb điều hướng cho các trang admin. */
export function Breadcrumbs({ items, className }: BreadcrumbsProps) {
  return (
    <nav
      aria-label="Breadcrumb"
      className={cn('flex items-center gap-1 text-xs text-muted-foreground mb-2', className)}
    >
      <Link to="/admin" className="hover:text-foreground transition-colors" aria-label="Trang chủ admin">
        <Home className="h-3.5 w-3.5" />
      </Link>
      {items.map((item, idx) => (
        <span key={idx} className="flex items-center gap-1">
          <ChevronRight className="h-3 w-3 text-muted-foreground/60" />
          {item.to ? (
            <Link
              to={item.to}
              className={cn(
                'hover:text-foreground transition-colors',
                idx === items.length - 1 && 'text-foreground font-medium',
              )}
            >
              {item.label}
            </Link>
          ) : (
            <span className={cn(idx === items.length - 1 && 'text-foreground font-medium')}>
              {item.label}
            </span>
          )}
        </span>
      ))}
    </nav>
  )
}
