import { forwardRef, type SelectHTMLAttributes } from 'react'
import { ChevronDown } from 'lucide-react'
import { cn } from '@/lib/utils.ts'

export type SelectProps = SelectHTMLAttributes<HTMLSelectElement> & {
  /**
   * Bề rộng cho vỏ bọc ngoài.
   *
   * <p>`className` chỉ áp lên thẻ `<select>` bên trong, còn vỏ luôn `w-full` để
   * select lấp đầy ô của grid. Nên bề rộng truyền qua `className` sẽ thu nhỏ ô
   * nhưng vỏ vẫn tràn hết hàng, kéo mũi tên xuống mép phải vỏ — tức nằm xa khỏi
   * ô, thành mũi tên "lệch chỗ". Muốn đặt bề rộng cố định thì dùng prop này.
   */
  wrapperClassName?: string
}

/** Select dùng <select> gốc (accessible, không phụ thuộc Radix). */
export const Select = forwardRef<HTMLSelectElement, SelectProps>(function Select(
  { className, wrapperClassName, children, ...props },
  ref,
) {
  return (
    // `min-w-0` để select nằm trong flex/grid hẹp vẫn co lại được, thay vì
    // đẩy hàng chứa nó tràn ngang trên điện thoại.
    <div className={cn('relative w-full min-w-0', wrapperClassName)}>
      <select
        ref={ref}
        className={cn(
          'h-9 w-full appearance-none rounded-md border border-input bg-transparent px-3 pr-8 text-sm shadow-sm',
          'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring disabled:cursor-not-allowed disabled:opacity-50',
          className,
        )}
        {...props}
      >
        {children}
      </select>
      <ChevronDown
        className="pointer-events-none absolute right-2.5 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground"
        aria-hidden="true"
      />
    </div>
  )
})
