import { useState } from 'react'
import { Link } from 'react-router-dom'
import { History } from 'lucide-react'
import { getRecentlyViewed } from '@/lib/recently-viewed.ts'
import { formatCurrency } from '@/lib/format.ts'
import { ImageWithFallback } from '@/features/shared/ui/ImageWithFallback.tsx'

export function RecentlyViewedSection() {
  const [items] = useState(getRecentlyViewed)

  if (items.length === 0) {
    return null
  }

  return (
    <section className="space-y-5 pt-2">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border/60 pb-3">
        <div>
          <div className="inline-flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-primary mb-1">
            <History className="h-4 w-4" />
            <span>Lịch sử xem</span>
          </div>
          <h2 className="text-xl sm:text-2xl font-bold tracking-tight text-foreground">
            Sách bạn đã xem
          </h2>
        </div>
      </div>

      <div className="no-scrollbar -mx-2 flex gap-4 overflow-x-auto px-2 pb-2">
        {items.map((item) => (
          <Link
            key={item.id}
            to={`/books/${item.slug || item.id}`}
            className="group w-28 shrink-0 sm:w-32"
          >
            <div className="aspect-[3/4] overflow-hidden rounded-xl border border-border/70 bg-muted/60">
              <ImageWithFallback
                src={item.imageUrl}
                alt={item.title}
                className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-105"
                fallback={
                  <div className="flex h-full items-center justify-center p-4">
                    <History className="h-6 w-6 stroke-[1.5] text-muted-foreground/60" />
                  </div>
                }
              />
            </div>
            <p className="mt-2 line-clamp-2 min-h-[2rem] text-xs font-semibold text-foreground transition-colors group-hover:text-primary leading-snug">
              {item.title}
            </p>
            <p className="mt-1 text-xs font-black text-primary">{formatCurrency(item.price)}</p>
          </Link>
        ))}
      </div>
    </section>
  )
}