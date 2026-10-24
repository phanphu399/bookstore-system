import { useEffect, useRef, useState } from 'react'
import { Check, Copy } from 'lucide-react'
import { cn } from '@/lib/utils.ts'

interface CopyButtonProps {
  /** Chuỗi sao chép nguyên vẹn vào bộ nhớ tạm (mã đơn, mã giảm giá...). */
  value: string
  /** Nhãn tooltip + aria-label, ví dụ "Sao chép mã đơn hàng". */
  label?: string
  className?: string
}

/**
 * Nút copy vào bộ nhớ tạm: bấm một lần là dán được ngay (đặc biệt hợp với các
 * mã user phải gõ lại để tra cứu như mã đơn hàng). Phản hồi bằng icon
 * Copy → Check trong 1.5s thay vì toast để không che nội dung.
 */
export function CopyButton({ value, label = 'Sao chép', className }: CopyButtonProps) {
  const [copied, setCopied] = useState(false)
  const timerRef = useRef<number | null>(null)

  useEffect(() => {
    return () => {
      if (timerRef.current) window.clearTimeout(timerRef.current)
    }
  }, [])

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(value)
      setCopied(true)
      if (timerRef.current) window.clearTimeout(timerRef.current)
      timerRef.current = window.setTimeout(() => setCopied(false), 1500)
    } catch {
      setCopied(false)
    }
  }

  return (
    <button
      type="button"
      onClick={handleCopy}
      title={copied ? 'Đã sao chép' : label}
      aria-label={copied ? 'Đã sao chép' : label}
      className={cn(
        'inline-flex h-6 w-6 shrink-0 items-center justify-center rounded-md text-muted-foreground transition-colors hover:bg-muted hover:text-foreground cursor-pointer',
        copied && 'text-emerald-600 dark:text-emerald-400',
        className,
      )}
    >
      {copied ? <Check className="h-3.5 w-3.5" /> : <Copy className="h-3.5 w-3.5" />}
    </button>
  )
}
