import { useEffect, useState } from 'react'
import { ExternalLink, Eye, Laptop, RotateCw, Smartphone } from 'lucide-react'
import { Dialog } from '@/features/shared/ui/Dialog.tsx'
import { cn } from '@/lib/utils.ts'

/**
 * Cửa sổ xem trước giao diện cửa hàng, nằm ngay trên trang quản trị.
 *
 * <p>Bên trong là iframe nạp đúng ứng dụng cửa hàng (cùng origin nên dùng chung
 * session/token với admin), vì vậy admin xem được **cả hệ thống** chứ không
 * chỉ một trang: bấm header, tìm kiếm, mở danh mục, giỏ hàng… đều chạy thật
 * ngay trong khung này. Cờ `preview=true` khiến CustomerLayout hiện thanh
 * "Đang xem trước" thay vì rút gọn giao diện, để admin không lạc trong khung
 * xem và luôn biết mình đang ở đâu.
 */
export function StorefrontPreviewDialog({
  open,
  url,
  title,
  subtitle = 'Hiển thị thực tế trên giao diện khách hàng — bấm bên trong để xem toàn bộ hệ thống',
  onClose,
}: {
  open: boolean
  /** Đường dẫn cửa hàng, VD `/books/clean-code` hoặc `/`. */
  url: string
  title: string
  subtitle?: string
  onClose: () => void
}) {
  const [device, setDevice] = useState<'desktop' | 'mobile'>('desktop')
  const [reloadKey, setReloadKey] = useState(0)

  // Đóng khung xem thì bỏ luôn kích thước màn hình đã chọn, lần mở sau bắt đầu
  // lại từ desktop cho khỏi nhầm.
  useEffect(() => {
    if (!open) setDevice('desktop')
  }, [open])

  const src = `${url}${url.includes('?') ? '&' : '?'}preview=true`

  return (
    <Dialog
      open={open}
      onClose={onClose}
      // `h-[...]` là thay đổi duy nhất so với bản trước: hộp thoại trước đây
      // chỉ cao đúng bằng nội dung (iframe ~320px) vì chiều cao mặc định là auto,
      // nên `flex-1` ở các tầng bên trong không có chỗ trống để chia. Đặt chiều
      // cao xác định theo khung nhìn (≤ 88dvh, luôn nhỏ hơn `max-h-[90dvh]` sẵn
      // có của Dialog nên không bao giờ tràn) thì iframe tự giãn hết phần chiều
      // cao còn lại. Mốc 875px ứng với tỉ lệ 16:10 với bề rộng tối đa 1400px.
      className="flex h-[min(88dvh,875px)] w-[calc(100%-0.5rem)] max-w-[min(1400px,calc(100vw-1rem))] flex-col overflow-hidden p-3 sm:w-[calc(100%-2rem)] sm:max-w-[min(1400px,calc(100vw-2rem))] sm:p-4"
      scrollable={false}
      title={
        <div className="flex items-center justify-between gap-3 w-full pr-6 flex-wrap">
          <div className="flex items-center gap-2 min-w-0">
            <Eye className="h-4 w-4 text-primary shrink-0" />
            <div className="min-w-0">
              <span className="font-bold text-sm block truncate">Xem trước: {title}</span>
              <span className="text-[11px] text-muted-foreground font-normal block">
                {subtitle}
              </span>
            </div>
          </div>

          <div className="flex items-center gap-2 shrink-0">
            {/* Chuyển khung xem: desktop / mobile */}
            <div className="flex items-center rounded-lg border bg-muted/40 p-0.5">
              <button
                type="button"
                onClick={() => setDevice('desktop')}
                className={cn(
                  'flex items-center gap-1 rounded-md px-2.5 py-1 text-xs font-semibold transition-all',
                  device === 'desktop'
                    ? 'bg-background text-foreground shadow-2xs'
                    : 'text-muted-foreground hover:text-foreground',
                )}
                title="Xem trên máy tính"
              >
                <Laptop className="h-3.5 w-3.5" />
                <span className="hidden sm:inline">Desktop</span>
              </button>
              <button
                type="button"
                onClick={() => setDevice('mobile')}
                className={cn(
                  'flex items-center gap-1 rounded-md px-2.5 py-1 text-xs font-semibold transition-all',
                  device === 'mobile'
                    ? 'bg-background text-foreground shadow-2xs'
                    : 'text-muted-foreground hover:text-foreground',
                )}
                title="Xem trên điện thoại (390px)"
              >
                <Smartphone className="h-3.5 w-3.5" />
                <span className="hidden sm:inline">Mobile</span>
              </button>
            </div>

            <button
              type="button"
              onClick={() => setReloadKey((key) => key + 1)}
              className="inline-flex h-8 w-8 items-center justify-center rounded-lg border bg-background text-muted-foreground transition-colors hover:bg-muted hover:text-foreground"
              title="Tải lại khung xem"
              aria-label="Tải lại khung xem"
            >
              <RotateCw className="h-3.5 w-3.5" />
            </button>

            {/* Lối thoát khi cần soi rõ trên tab riêng — không phải hành vi mặc định. */}
            <a
              href={src}
              target="_blank"
              rel="noopener noreferrer"
              className="inline-flex h-8 w-8 items-center justify-center rounded-lg border bg-background text-muted-foreground transition-colors hover:bg-muted hover:text-foreground"
              title="Mở trang này ở tab mới"
              aria-label="Mở trang này ở tab mới"
            >
              <ExternalLink className="h-3.5 w-3.5" />
            </a>
          </div>
        </div>
      }
    >
      <div className="flex min-h-0 flex-1 flex-col">
        {device === 'mobile' ? (
          // Khung điện thoại co theo bề ngang khung xem, không vỡ trên máy tính
          // nhỏ/mở popup trên điện thoại.
          <div className="flex min-h-0 flex-1 justify-center">
            <div className="flex w-[min(390px,100%)] flex-col overflow-hidden rounded-[30px] border-[8px] border-slate-800 bg-slate-800 shadow-2xl">
              <div className="mx-auto my-1.5 h-1.5 w-16 shrink-0 rounded-full bg-slate-700" />
              <iframe
                key={`${src}-${device}-${reloadKey}`}
                title={`Xem trước ${title} trên Mobile`}
                src={src}
                className="min-h-[360px] w-full flex-1 bg-background"
              />
            </div>
          </div>
        ) : (
          <div className="flex min-h-0 flex-1 overflow-hidden rounded-xl border border-border/60 bg-muted/20 p-1.5 shadow-inner">
            <iframe
              key={`${src}-${device}-${reloadKey}`}
              title={`Xem trước ${title} trên Desktop`}
              src={src}
              className="min-h-[320px] w-full flex-1 rounded-lg border border-border/50 bg-background"
            />
          </div>
        )}
      </div>
    </Dialog>
  )
}
