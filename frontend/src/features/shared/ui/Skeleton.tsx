import { cn } from '@/lib/utils.ts'

export function Skeleton({ className }: { className?: string }) {
  return <div className={cn('animate-pulse rounded-md bg-muted', className)} />
}

/** Lưới skeleton cho card sách. */
export function CardGridSkeleton({ count = 8, className }: { count?: number; className?: string }) {
  return (
    <div className={cn('grid grid-cols-2 gap-3.5 sm:grid-cols-3 lg:grid-cols-4 sm:gap-4 lg:gap-5', className)}>
      {Array.from({ length: count }).map((_, index) => (
        <div key={index} className="flex flex-col rounded-2xl border border-border/70 bg-card overflow-hidden">
          <div className="aspect-[3/4] w-full bg-muted/60 flex items-center justify-center">
            <Skeleton className="h-full w-full" />
          </div>
          <div className="flex flex-1 flex-col p-3 sm:p-3.5">
            <Skeleton className="h-10 w-full rounded" />
            <Skeleton className="mt-1 h-3.5 w-1/2 rounded" />
            <div className="mt-2.5 flex items-center justify-between">
              <Skeleton className="h-3.5 w-14 rounded" />
              <Skeleton className="h-3.5 w-16 rounded" />
            </div>
            <div className="mt-auto pt-2.5 border-t border-border/40 flex justify-between items-center">
              <Skeleton className="h-5 w-20 rounded" />
              <Skeleton className="h-8 w-8 rounded-full" />
            </div>
          </div>
        </div>
      ))}
    </div>
  )
}

/** Skeleton cho bảng dữ liệu. */
export function TableSkeleton({ rows = 6 }: { rows?: number }) {
  return (
    <div className="space-y-2">
      {Array.from({ length: rows }).map((_, index) => (
        <Skeleton key={index} className="h-10 w-full" />
      ))}
    </div>
  )
}

/** Skeleton cho thẻ thống kê KPI trên Dashboard. */
export function StatCardSkeleton() {
  return (
    <div className="rounded-2xl border bg-card p-5 space-y-3">
      <div className="flex items-start justify-between">
        <div className="space-y-2">
          <Skeleton className="h-3 w-20" />
          <Skeleton className="h-7 w-28" />
        </div>
        <Skeleton className="h-11 w-11 rounded-xl" />
      </div>
      <div className="flex items-end justify-between pt-2 border-t border-border/40">
        <Skeleton className="h-4 w-16" />
        <Skeleton className="h-9 w-24" />
      </div>
    </div>
  )
}
