import { Link } from 'react-router-dom'
import { Heart } from 'lucide-react'
import { useFavorites } from '@/features/favorites/hooks/useFavorites.ts'
import { BookGrid } from '@/features/shared/components/BookGrid.tsx'
import { buttonVariants } from '@/features/shared/ui/button-variants.ts'
import { EmptyState } from '@/features/shared/ui/EmptyState.tsx'
import { CardGridSkeleton } from '@/features/shared/ui/Skeleton.tsx'
import { cn } from '@/lib/utils.ts'

export function WishlistPage() {
  const { items, count, isLoading } = useFavorites()

  return (
    <div className="space-y-8">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <div className="mb-1 inline-flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-rose-500">
            <Heart className="h-4 w-4" />
            <span>Wishlist</span>
          </div>
          <h1 className="text-2xl font-extrabold tracking-tight text-foreground sm:text-3xl">
            Sách yêu thích của bạn
          </h1>
          <p className="mt-1 text-sm text-muted-foreground">
            {count > 0
              ? `${count} cuốn sách — lưu trữ đồng bộ theo tài khoản của bạn.`
              : 'Lưu những cuốn sách bạn quan tâm để xem lại nhanh chóng.'}
          </p>
        </div>
      </div>

      {isLoading ? (
        <CardGridSkeleton count={8} />
      ) : items.length === 0 ? (
        <EmptyState
          icon={Heart}
          title="Chưa có sách yêu thích nào"
          description="Nhấn vào biểu tượng trái tim trên mỗi cuốn sách để lưu vào danh sách này."
          action={
            <Link to="/books" className={cn(buttonVariants({ size: 'sm' }), 'rounded-full')}>
              Khám phá kho sách
            </Link>
          }
        />
      ) : (
        <BookGrid books={items.map((item) => item.book)} />
      )}
    </div>
  )
}