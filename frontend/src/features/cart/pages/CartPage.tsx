import { Link, useNavigate } from 'react-router-dom'
import {
  ArrowRight,
  CheckCircle2,
  Minus,
  Plus,
  ShoppingCart,
  Trash2,
  Truck,
} from 'lucide-react'
import { formatCurrency, formatNumber } from '@/lib/format.ts'
import { useCartView, useCartMutations } from '@/features/cart/hooks/useCartView.ts'
import { Button } from '@/features/shared/ui/Button.tsx'
import { ImageWithFallback } from '@/features/shared/ui/ImageWithFallback.tsx'
import { EmptyState } from '@/features/shared/ui/EmptyState.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { PageSpinner } from '@/features/shared/ui/Spinner.tsx'
import { PageHeader } from '@/features/shared/ui/PageHeader.tsx'

/**
 * Giỏ hàng thế hệ mới (Modern & Frictionless UX):
 * - Danh sách sản phẩm dạng card sang trọng, cập nhật số lượng tức thì
 * - Cột tóm tắt đơn hàng cố định (sticky) với miễn phí vận chuyển
 * - Trải nghiệm tối ưu trên cả desktop lẫn màn hình di động
 */
export function CartPage() {
  const navigate = useNavigate()

  // Giỏ server (đã đăng nhập) hoặc giỏ localStorage (khách vãng lai)
  const cart = useCartView()
  const { update: updateItem, remove: removeItem } = useCartMutations()

  if (cart.isLoading) return <PageSpinner label="Đang tải giỏ hàng của bạn…" />
  if (cart.isError) return <ErrorState error={cart.error} onRetry={() => cart.refetch()} />

  const data = cart.data
  if (!data || data.items.length === 0) {
    return (
      <div className="space-y-6 max-w-2xl mx-auto py-8">
        <PageHeader title="Giỏ Hàng Của Bạn" />
        <EmptyState
          icon={ShoppingCart}
          title="Giỏ hàng của bạn đang trống"
          description="Bạn chưa chọn cuốn sách nào. Hãy khám phá kho sách đa dạng của chúng tôi để chọn những cuốn sách yêu thích nhé!"
          action={
            <Button size="lg" className="rounded-xl" onClick={() => navigate('/books')}>
              Khám phá sách ngay
            </Button>
          }
        />
      </div>
    )
  }

  return (
    <div className="space-y-8 max-w-6xl mx-auto">
      <PageHeader
        title="Giỏ Hàng"
        description={`Bạn đang có ${formatNumber(data.totalItems)} cuốn sách trong giỏ hàng`}
      />

      <div className="grid gap-8 lg:grid-cols-[1fr_360px] items-start">
        {/* Left Area: Cart Items List */}
        <div className="space-y-4">
          <div className="flex items-center justify-between border-b pb-3 text-xs font-semibold text-muted-foreground uppercase tracking-wider">
            <span>Sản phẩm</span>
            <span className="hidden sm:inline">Số lượng &amp; Thành tiền</span>
          </div>

          <div className="space-y-3">
            {data.items.map((item) => (
              <div
                key={item.cartItemId}
                className="flex flex-col sm:flex-row items-start sm:items-center justify-between gap-4 rounded-2xl border border-border/70 bg-card p-4 shadow-2xs transition-shadow hover:shadow-xs"
              >
                {/* Book info & image */}
                <div className="flex items-center gap-3.5 flex-1 min-w-0">
                  <Link to={`/books/${item.slug}`} className="shrink-0">
                    <div className="h-22 w-16 overflow-hidden rounded-lg border bg-muted shadow-2xs">
                      <ImageWithFallback
                        src={item.imageUrl}
                        alt={item.title}
                        className="h-full w-full object-cover transition-transform hover:scale-105"
                        fallback={<span className="text-xs text-muted-foreground p-2">Sách</span>}
                      />
                    </div>
                  </Link>

                  <div className="flex min-w-0 flex-1 flex-col gap-1">
                    <Link
                      to={`/books/${item.slug}`}
                      className="line-clamp-2 text-sm font-semibold text-foreground hover:text-primary transition-colors"
                      title={item.title}
                    >
                      {item.title}
                    </Link>
                    <p className="text-xs font-semibold text-primary">
                      {formatCurrency(item.price)}
                    </p>
                    {!item.inStock && (
                      <p className="text-[11px] text-destructive font-medium">
                        Sản phẩm hiện đã hết hàng, vui lòng xoá khỏi giỏ.
                      </p>
                    )}
                  </div>
                </div>

                {/* Stepper, line total and delete button */}
                <div className="flex items-center justify-between sm:justify-end gap-4 w-full sm:w-auto border-t sm:border-t-0 pt-2 sm:pt-0">
                  {/* Quantity Stepper */}
                  <div className="flex items-center rounded-lg border border-input bg-background">
                    <Button
                      variant="ghost"
                      size="icon"
                      className="h-7 w-7 rounded-none"
                      aria-label="Giảm số lượng"
                      disabled={item.quantity <= 1 || updateItem.isPending}
                      onClick={() =>
                        updateItem.mutate({ itemId: item.cartItemId, quantity: item.quantity - 1 })
                      }
                    >
                      <Minus className="h-3 w-3" />
                    </Button>
                    <span className="w-8 text-center text-xs font-semibold">{item.quantity}</span>
                    <Button
                      variant="ghost"
                      size="icon"
                      className="h-7 w-7 rounded-none"
                      aria-label="Tăng số lượng"
                      disabled={updateItem.isPending}
                      onClick={() =>
                        updateItem.mutate({ itemId: item.cartItemId, quantity: item.quantity + 1 })
                      }
                    >
                      <Plus className="h-3 w-3" />
                    </Button>
                  </div>

                  {/* Line Total */}
                  <div className="text-right min-w-[100px]">
                    <span className="text-sm font-bold text-foreground block">
                      {formatCurrency(item.subtotal)}
                    </span>
                  </div>

                  {/* Remove Button */}
                  <Button
                    variant="ghost"
                    size="icon"
                    className="h-8 w-8 text-muted-foreground hover:text-destructive transition-colors"
                    disabled={removeItem.isPending}
                    onClick={() => removeItem.mutate(item.cartItemId)}
                    title="Xoá khỏi giỏ"
                  >
                    <Trash2 className="h-4 w-4" />
                  </Button>
                </div>
              </div>
            ))}
          </div>

          <div className="pt-2">
            <Link to="/books" className="text-xs font-semibold text-primary hover:underline inline-flex items-center gap-1">
              &larr; Tiếp tục chọn thêm sách khác
            </Link>
          </div>
        </div>

        {/* Right Area: Order Summary Box (Sticky) */}
        <div className="space-y-4 lg:sticky lg:top-24">
          <div className="rounded-2xl border bg-card p-5 space-y-4 shadow-sm">
            <h3 className="font-bold text-base text-foreground border-b pb-3">Tóm Tắt Đơn Hàng</h3>

            <div className="space-y-2.5 text-xs">
              <div className="flex justify-between text-muted-foreground">
                <span>Số lượng sản phẩm</span>
                <span className="font-medium text-foreground">{data.totalItems} cuốn</span>
              </div>
              <div className="flex justify-between text-muted-foreground">
                <span>Tạm tính</span>
                <span className="font-medium text-foreground">{formatCurrency(data.totalAmount)}</span>
              </div>
              <div className="flex justify-between text-muted-foreground">
                <span>Phí vận chuyển</span>
                <span className="font-medium text-emerald-600 dark:text-emerald-400">Miễn phí toàn quốc</span>
              </div>
            </div>

            <div className="border-t pt-3 flex items-baseline justify-between">
              <span className="text-sm font-bold text-foreground">Tổng thanh toán:</span>
              <span className="text-2xl font-extrabold text-primary tracking-tight">
                {formatCurrency(data.totalAmount)}
              </span>
            </div>

            <Button
              size="lg"
              className="w-full rounded-xl font-semibold h-12 shadow-sm text-sm"
              onClick={() => navigate('/checkout')}
            >
              Tiến hành đặt hàng <ArrowRight className="ml-2 h-4 w-4" />
            </Button>

            {/* Trust guarantees */}
            <div className="pt-3 border-t space-y-2 text-[11px] text-muted-foreground">
              <div className="flex items-center gap-2">
                <CheckCircle2 className="h-3.5 w-3.5 text-emerald-500" />
                <span>Bảo mật thông tin thanh toán tuyệt đối</span>
              </div>
              <div className="flex items-center gap-2">
                <Truck className="h-3.5 w-3.5 text-primary" />
                <span>Đóng gói chống sốc &amp; giao hàng cẩn thận</span>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  )
}
