import { useState } from 'react'
import { motion, AnimatePresence } from 'framer-motion'
import { Download, X } from 'lucide-react'
import { usePwaInstall } from '@/app/hooks/usePwaInstall.ts'
import { Button } from '@/features/shared/ui/Button.tsx'

/**
 * Banner gợi ý cài đặt Novera như app (docs UC #12 PWA).
 * Chỉ hiện khi trình duyệt bắn beforeinstallprompt; tự ẩn sau khi cài xong.
 */
export function PwaInstallPrompt() {
  const { canInstall, install } = usePwaInstall()
  const [dismissed, setDismissed] = useState(false)

  const isDesktop = typeof window !== 'undefined' && window.innerWidth >= 768
  const visible = canInstall && !dismissed && !isDesktop

  if (!visible) return null

  return (
    <AnimatePresence>
      <motion.div
        initial={{ opacity: 0, y: 24 }}
        animate={{ opacity: 1, y: 0 }}
        exit={{ opacity: 0, y: 24 }}
        className="pointer-events-auto fixed inset-x-0 bottom-24 z-[90] mx-auto flex w-[min(92vw,26rem)] items-center gap-3 rounded-2xl border border-border/80 bg-card/95 p-3 shadow-2xl backdrop-blur md:hidden"
      >
        <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-primary/10 text-primary">
          <Download className="h-5 w-5" />
        </div>
        <div className="min-w-0 flex-1">
          <p className="text-sm font-semibold text-foreground">Cài Novera làm ứng dụng</p>
          <p className="text-[11px] text-muted-foreground">Dùng ngoài trình duyệt, mở nhanh hơn.</p>
        </div>
        <Button size="sm" className="rounded-full" onClick={() => void install()}>
          Cài đặt
        </Button>
        <button
          type="button"
          aria-label="Đóng gợi ý cài đặt"
          onClick={() => setDismissed(true)}
          className="rounded-full p-1 text-muted-foreground hover:bg-muted/60 hover:text-foreground"
        >
          <X className="h-4 w-4" />
        </button>
      </motion.div>
    </AnimatePresence>
  )
}
