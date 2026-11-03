import { useEffect } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { motion, AnimatePresence } from 'framer-motion'
import {
  ArrowRight,
  BookOpen,
  CheckCircle2,
  Minus,
  Plus,
  ShoppingCart,
  Trash2,
  Truck,
  X,
} from 'lucide-react'
import { formatCurrency } from '@/lib/format.ts'
import { useCartView, useCartMutations } from '@/features/cart/hooks/useCartView.ts'
import { Button } from '@/features/shared/ui/Button.tsx'
import { ImageWithFallback } from '@/features/shared/ui/ImageWithFallback.tsx'

interface CartDrawerProps {
  open: boolean
  onClose: () => void
}

const FREESHIP_THRESHOLD = 250000 // 250.000 VND

/**
 * Slide-over Cart Drawer cao cấp:
 * - Trượt mượt mà từ cạnh phải màn hình
 * - Thanh tiến độ Miễn phí vận chuyển (Freeship progress bar)
 * - Tăng giảm số lượng, xoá sản phẩm tức thì
 * - Tóm tắt chi phí & lối tắt thanh toán 1-chạm
 */
export function CartDrawer({ open, onClose }: CartDrawerProps) {
  const navigate = useNavigate()

  // Khóa scroll body khi drawer mở
  useEffect(() => {
    if (open) {
      const prevOverflow = document.body.style.overflow
      document.body.style.overflow = 'hidden'
      return () => {
        document.body.style.overflow = prevOverflow
      }
    }
  }, [open])

  // Lắng nghe phím ESC để đóng
  useEffect(() => {
    if (!open) return
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose()
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [open, onClose])

  // Giỏ server (mới fetch khi mở) hoặc giỏ localStorage của khách
  const cart = useCartView({ enabled: open })
  const { update: updateItem, remove: removeItem } = useCartMutations()

  const items = cart.data?.items ?? []
  const totalAmount = cart.data?.totalAmount ?? 0
  const freeshipProgress = Math.min(100, Math.round((totalAmount / FREESHIP_THRESHOLD) * 100))
  const remainingForFreeship = Math.max(0, FREESHIP_THRESHOLD - totalAmount)

  const handleCheckout = () => {
    onClose()
    navigate('/checkout')
  }

  const handleViewCart = () => {
    onClose()
    navigate('/cart')
  }

  return (
    <AnimatePresence>
      {open && (
        <div className="fixed inset-0 z-50 flex justify-end">
          {/* Backdrop mờ */}
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.25 }}
            onClick={onClose}
            className="fixed inset-0 bg-black/60 backdrop-blur-xs"
          />

          {/* Drawer Container trượt từ phải sang */}
          <motion.div
            initial={{ x: '100%' }}
            animate={{ x: 0 }}
            exit={{ x: '100%' }}
            transition={{ type: 'spring', damping: 28, stiffness: 280 }}
            className="relative z-10 flex h-full w-full max-w-md flex-col bg-background shadow-2xl border-l border-border/80"
          >
            {/* Header */}
            <div className="flex items-center justify-between border-b border-border/70 px-5 py-4">
              <div className="flex items-center gap-2.5">
                <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-primary/10 text-primary">
                  <ShoppingCart className="h-5 w-5" />
                </div>
                <div>
                  <h3 className="text-base font-bold text-foreground">Giỏ hàng của bạn</h3>
                  <p className="text-xs text-muted-foreground">
                    {items.length > 0 ? `${items.length} đầu sách đang chọn` : 'Chưa có sản phẩm'}
                  </p>
                </div>
              </div>

              <Button
                variant="ghost"
                size="icon"
                className="h-8 w-8 rounded-full"
                onClick={onClose}
                aria-label="Đóng giỏ hàng"
              >
                <X className="h-4 w-4" />
              </Button>
            </div>

            {/* Freeship Progress Bar */}
            {items.length > 0 && (
              <div className="border-b border-border/60 bg-muted/30 px-5 py-3 space-y-1.5">
                <div className="flex items-center justify-between text-xs">
                  <span className="flex items-center gap-1.5 font-semibold text-foreground">
                    <Truck className="h-3.5 w-3.5 text-primary" />
                    {remainingForFreeship === 0 ? (
                      <span className="text-emerald-600 dark:text-emerald-400 font-bold flex items-center gap-1">
                        <CheckCircle2 className="h-3.5 w-3.5" /> Đã đủ điều kiện FREESHIP!
                      </span>
                    ) : (
                      <span>
                        Mua thêm <strong className="text-primary">{formatCurrency(remainingForFreeship)}</strong> để được Freeship
                      </span>
                    )}
                  </span>
                  <span className="font-bold text-muted-foreground text-[11px]">{freeshipProgress}%</span>
                </div>
                <div className="h-2 w-full overflow-hidden rounded-full bg-muted">
                  <div
                    className="h-full rounded-full bg-gradient-to-r from-primary to-emerald-500 transition-all duration-500"
                    style={{ width: `${freeshipProgress}%` }}
                  />
                </div>
              </div>
            )}

            {/* Items List */}
            <div className="flex-1 overflow-y-auto p-5 space-y-4">
              {cart.isLoading ? (
                <div className="space-y-4 pt-4">
                  {Array.from({ length: 3 }).map((_, i) => (
                    <div key={i} className="flex gap-3 animate-pulse">
                      <div className="h-20 w-16 rounded-lg bg-muted" />
                      <div className="flex-1 space-y-2 py-1">
                        <div className="h-4 w-3/4 rounded bg-muted" />
                        <div className="h-3 w-1/2 rounded bg-muted" />
                        <div className="h-4 w-1/3 rounded bg-muted" />
                      </div>
                    </div>
                  ))}
                </div>
              ) : items.length === 0 ? (
                <div className="flex h-full flex-col items-center justify-center gap-4 text-center py-12">
                  <div className="flex h-16 w-16 items-center justify-center rounded-2xl bg-muted/80 text-muted-foreground">
                    <ShoppingCart className="h-8 w-8 stroke-[1.5]" />
                  </div>
                  <div className="space-y-1">
                    <p className="font-bold text-foreground">Giỏ hàng đang trống</p>
                    <p className="text-xs text-muted-foreground max-w-xs">
                      Hãy thêm những cuốn sách hay vào giỏ để tiếp tục hành trình nâng tầm tri thức nhé!
                    </p>
                  </div>
                  <Button
                    onClick={() => {
                      onClose()
                      navigate('/books')
                    }}
                    className="rounded-xl px-5 h-10 font-bold"
                  >
                    Khám phá kho sách ngay
                  </Button>
                </div>
              ) : (
                items.map((item) => (
                  <div
                    key={item.cartItemId}
                    className="flex gap-3.5 rounded-2xl border border-border/70 bg-card p-3 shadow-2xs hover:border-primary/40 transition-colors"
                  >
                    {/* Bìa sách nhỏ */}
                    <Link
                      to={`/books/${item.slug || item.bookId}`}
                      onClick={onClose}
                      className="relative h-20 w-15 shrink-0 overflow-hidden rounded-xl border border-border/70 bg-muted/60"
                    >
                      <ImageWithFallback
                        src={item.imageUrl}
                        alt={item.title}
                        className="h-full w-full object-cover"
                        fallback={<BookOpen className="h-5 w-5 m-auto text-muted-foreground/60" />}
                      />
                    </Link>

                    {/* Thông tin */}
                    <div className="flex flex-1 flex-col justify-between min-w-0">
                      <div>
                        <Link
                          to={`/books/${item.slug || item.bookId}`}
                          onClick={onClose}
                          className="line-clamp-1 text-xs font-bold text-foreground hover:text-primary transition-colors"
                        >
                          {item.title}
                        </Link>
                        <p className="text-xs font-black text-primary mt-0.5">
                          {formatCurrency(item.price)}
                        </p>
                      </div>

                      <div className="flex items-center justify-between pt-1">
                        {/* Bộ tăng giảm số lượng */}
                        <div className="flex items-center rounded-lg border border-border/80 bg-muted/40 h-7 px-1">
                          <button
                            type="button"
                            onClick={() =>
                              updateItem.mutate({
                                itemId: item.cartItemId,
                                quantity: Math.max(1, item.quantity - 1),
                              })
                            }
                            disabled={item.quantity <= 1 || updateItem.isPending}
                            className="flex h-5 w-5 items-center justify-center text-muted-foreground hover:text-foreground disabled:opacity-30"
                            aria-label="Giảm"
                          >
                            <Minus className="h-3 w-3" />
                          </button>
                          <span className="w-5 text-center text-xs font-bold tabular-nums text-foreground">
                            {item.quantity}
                          </span>
                          <button
                            type="button"
                            onClick={() =>
                              updateItem.mutate({
                                itemId: item.cartItemId,
                                quantity: item.quantity + 1,
                              })
                            }
                            disabled={updateItem.isPending}
                            className="flex h-5 w-5 items-center justify-center text-muted-foreground hover:text-foreground disabled:opacity-30"
                            aria-label="Tăng"
                          >
                            <Plus className="h-3 w-3" />
                          </button>
                        </div>

                        {/* Nút xoá */}
                        <button
                          type="button"
                          onClick={() => removeItem.mutate(item.cartItemId)}
                          disabled={removeItem.isPending}
                          className="flex h-7 w-7 items-center justify-center rounded-lg text-muted-foreground hover:text-destructive hover:bg-destructive/10 transition-colors"
                          title="Xoá khỏi giỏ"
                          aria-label={`Xoá ${item.title}`}
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      </div>
                    </div>
                  </div>
                ))
              )}
            </div>

            {/* Footer Summary & Checkout Actions */}
            {items.length > 0 && (
              <div className="border-t border-border/70 bg-card p-5 space-y-3 shadow-lg">
                <div className="flex items-baseline justify-between">
                  <span className="text-xs text-muted-foreground font-medium">Tổng tiền tạm tính:</span>
                  <span className="text-xl font-black text-primary tracking-tight">
                    {formatCurrency(totalAmount)}
                  </span>
                </div>

                <div className="space-y-2">
                  <Button
                    onClick={handleCheckout}
                    className="w-full h-11 rounded-xl font-bold bg-primary hover:bg-primary/90 text-primary-foreground shadow-md shadow-primary/20 flex items-center justify-center gap-2"
                  >
                    <span>Tiến hành thanh toán</span>
                    <ArrowRight className="h-4 w-4" />
                  </Button>

                  <Button
                    variant="outline"
                    onClick={handleViewCart}
                    className="w-full h-10 rounded-xl font-semibold text-xs"
                  >
                    Xem chi tiết giỏ hàng
                  </Button>
                </div>
              </div>
            )}
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  )
}
