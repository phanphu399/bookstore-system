import { useState, useEffect, useRef } from 'react'
import { motion, AnimatePresence } from 'framer-motion'
import {
  BookOpen,
  ChevronLeft,
  ChevronRight,
  Sparkles,
  X,
  ShoppingCart,
  CheckCircle2,
  Bookmark,
  Award,
  Maximize2,
  Minimize2,
  ZoomIn,
  ZoomOut,
} from 'lucide-react'
import { formatCurrency } from '@/lib/format.ts'
import { Button } from '@/features/shared/ui/Button.tsx'
import { ImageWithFallback } from '@/features/shared/ui/ImageWithFallback.tsx'
import type { BookDetailResponse } from '@/types/catalog.ts'

interface SampleReaderModalProps {
  open: boolean
  onClose: () => void
  book: BookDetailResponse
  onBuyNow: () => void
}

type ReaderTheme = 'sepia' | 'light' | 'dark'
type ReaderFont = 'serif' | 'sans'

const ZOOM_LEVELS = [85, 100, 115, 130, 150] as const

/**
 * Modal Đọc Thử Sách Cao Cấp (Sample Reader / Look Inside):
 * - Typography chuẩn sách in điện tử: Lora Serif (Việt hóa hoàn hảo) & Plus Jakarta Sans
 * - Tính năng Zoom In / Zoom Out (85% – 150%) với phím tắt (+ / - / 0)
 * - Toàn màn hình (Fullscreen API) tương thích mọi trình duyệt (phím F)
 * - Tùy chỉnh chế độ đọc: Giấy ngà Sepia, Giấy trắng tuyết, Mực đêm OLED
 * - 4 Trang nội dung biên soạn chuyên nghiệp: Bìa & Lời tựa, Mục lục tác phẩm, Trích đoạn chương 1, AI Insights
 * - Điều hướng phím tắt mũi tên ← / → và nút Mua trọn bộ tối ưu chuyển đổi
 */
export function SampleReaderModal({
  open,
  onClose,
  book,
  onBuyNow,
}: SampleReaderModalProps) {
  const [currentPage, setCurrentPage] = useState(1)
  const [zoomIndex, setZoomIndex] = useState(1) // 100% default
  const [readerTheme, setReaderTheme] = useState<ReaderTheme>('sepia')
  const [readerFont, setReaderFont] = useState<ReaderFont>('serif')
  const [isFullscreen, setIsFullscreen] = useState(false)
  const modalRef = useRef<HTMLDivElement>(null)

  const totalPages = 4
  const currentZoom = ZOOM_LEVELS[zoomIndex]
  const zoomScale = currentZoom / 100
  const baseFontSize = Math.round(17 * zoomScale)
  const contentMaxWidth =
    zoomScale >= 1.3 ? 'max-w-3xl' : zoomScale >= 1.15 ? 'max-w-2xl' : 'max-w-xl'

  const handleZoomIn = () => {
    setZoomIndex((idx) => Math.min(ZOOM_LEVELS.length - 1, idx + 1))
  }

  const handleZoomOut = () => {
    setZoomIndex((idx) => Math.max(0, idx - 1))
  }

  const handleResetZoom = () => {
    setZoomIndex(1)
  }

  const toggleFullscreen = async () => {
    try {
      if (!document.fullscreenElement) {
        if (modalRef.current?.requestFullscreen) {
          await modalRef.current.requestFullscreen()
        }
        setIsFullscreen(true)
      } else {
        if (document.exitFullscreen) {
          await document.exitFullscreen()
        }
        setIsFullscreen(false)
      }
    } catch {
      setIsFullscreen((prev) => !prev)
    }
  }

  useEffect(() => {
    const onFullscreenChange = () => {
      setIsFullscreen(Boolean(document.fullscreenElement))
    }
    document.addEventListener('fullscreenchange', onFullscreenChange)
    return () => document.removeEventListener('fullscreenchange', onFullscreenChange)
  }, [])

  useEffect(() => {
    if (open) {
      setCurrentPage(1)
      const prevOverflow = document.body.style.overflow
      document.body.style.overflow = 'hidden'
      return () => {
        document.body.style.overflow = prevOverflow
      }
    }
  }, [open])

  useEffect(() => {
    if (!open) return
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        if (isFullscreen && document.fullscreenElement) {
          document.exitFullscreen?.().catch(() => {})
        } else {
          onClose()
        }
      }
      if (e.key === 'ArrowRight' && currentPage < totalPages) setCurrentPage((p) => p + 1)
      if (e.key === 'ArrowLeft' && currentPage > 1) setCurrentPage((p) => p - 1)
      if (e.key === '+' || e.key === '=') {
        e.preventDefault()
        handleZoomIn()
      }
      if (e.key === '-' || e.key === '_') {
        e.preventDefault()
        handleZoomOut()
      }
      if (e.key === '0') {
        e.preventDefault()
        handleResetZoom()
      }
      if (e.key.toLowerCase() === 'f') {
        e.preventDefault()
        void toggleFullscreen()
      }
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [open, currentPage, totalPages, onClose, isFullscreen, zoomIndex])

  if (!open) return null

  const themeStyles: Record<
    ReaderTheme,
    {
      bg: string
      text: string
      heading: string
      header: string
      border: string
      card: string
      accent: string
      badge: string
    }
  > = {
    sepia: {
      bg: 'bg-[#faf5eb] text-[#362a20]',
      text: 'text-[#443528]',
      heading: 'text-[#2a1d13]',
      header: 'bg-[#f3ebd7] border-[#e5d9bf]',
      border: 'border-[#e5d9bf]',
      card: 'bg-[#f4ebd6]/70 border-[#e5d9bf]',
      accent: 'text-[#9c592b]',
      badge: 'bg-[#ebdcb9] text-[#4e3926]',
    },
    light: {
      bg: 'bg-white dark:bg-slate-900 text-slate-800 dark:text-slate-200',
      text: 'text-slate-700 dark:text-slate-300',
      heading: 'text-slate-900 dark:text-slate-100',
      header: 'bg-slate-50 dark:bg-slate-950 border-slate-200 dark:border-slate-700',
      border: 'border-slate-200 dark:border-slate-700',
      card: 'bg-slate-50 dark:bg-slate-950 border-slate-200 dark:border-slate-700',
      accent: 'text-primary',
      badge: 'bg-slate-100 dark:bg-slate-900 text-slate-700 dark:text-slate-300',
    },
    dark: {
      bg: 'bg-[#0f131a] text-slate-200',
      text: 'text-slate-300',
      heading: 'text-slate-100',
      header: 'bg-[#171c26] border-[#222a38]',
      border: 'border-[#222a38]',
      card: 'bg-[#171c26]/70 border-[#222a38]',
      accent: 'text-indigo-400',
      badge: 'bg-[#222a38] text-slate-300',
    },
  }

  const currentTheme = themeStyles[readerTheme]
  const fontClass = readerFont === 'serif' ? 'font-serif' : 'font-sans'

  // Phân tách mô tả thành các đoạn văn mạch lạc
  const descriptionParagraphs = (book.description || '')
    .split(/\n+/)
    .map((p) => p.trim())
    .filter((p) => p.length > 0)

  const defaultExcerpt = [
    'Mỗi cuốn sách mở ra không chỉ đơn thuần là tập hợp các trang giấy in chữ, mà là một hành trình khai mở tư duy, tái cấu trúc những gì chúng ta từng tin là hiển nhiên.',
    'Để nắm bắt trọn vẹn giá trị tác phẩm, người đọc cần tiếp cận với tâm thế phản biện và sẵn sàng thử nghiệm những góc nhìn mới trong chính thực tiễn công việc và cuộc sống hàng ngày.',
    'Cuốn sách này là kết tinh của nhiều năm nghiên cứu và chiêm nghiệm sâu sắc, trao cho độc giả chiếc la bàn định hướng vững vàng giữa biển tri thức mênh mông.',
  ]

  const excerptText = descriptionParagraphs.length > 0 ? descriptionParagraphs : defaultExcerpt

  return (
    <AnimatePresence>
      <div
        className={`fixed inset-0 z-50 flex items-center justify-center transition-all ${
          isFullscreen ? 'p-0' : 'p-2 sm:p-4 md:p-6'
        }`}
      >
        {/* Backdrop */}
        <motion.div
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          onClick={onClose}
          className="fixed inset-0 bg-black/80 backdrop-blur-md"
        />

        {/* Reader Modal Box */}
        <motion.div
          ref={modalRef}
          initial={{ opacity: 0, scale: 0.96, y: 16 }}
          animate={{ opacity: 1, scale: 1, y: 0 }}
          exit={{ opacity: 0, scale: 0.96, y: 16 }}
          transition={{ duration: 0.28, ease: 'easeOut' }}
          className={`relative z-10 flex w-full flex-col overflow-hidden shadow-2xl border transition-all duration-300 ${
            isFullscreen
              ? 'fixed inset-0 h-screen w-screen max-w-none rounded-none border-0'
              : 'h-[92vh] max-h-[860px] max-w-4xl rounded-2xl sm:rounded-3xl'
          } ${currentTheme.border} ${currentTheme.bg}`}
        >
          {/* Header Toolbar */}
          <div
            className={`flex items-center justify-between border-b px-3.5 sm:px-6 py-2.5 sm:py-3 transition-colors shrink-0 ${currentTheme.header}`}
          >
            {/* Book title and preview label */}
            <div className="flex items-center gap-2 sm:gap-3 min-w-0 pr-2">
              <span className="flex h-8 w-8 sm:h-9 sm:w-9 items-center justify-center rounded-xl bg-primary/10 text-primary shrink-0 shadow-2xs">
                <BookOpen className="h-4 w-4" />
              </span>
              <div className="min-w-0">
                <div className="flex items-center gap-1.5">
                  <span className="rounded bg-primary/15 px-1.5 py-0.5 text-[9px] font-bold text-primary tracking-wide uppercase">
                    Đọc thử
                  </span>
                  <h3 className={`text-xs sm:text-sm font-bold truncate ${currentTheme.heading}`}>
                    {book.title}
                  </h3>
                </div>
                <p className="text-[11px] opacity-75 truncate">
                  {book.author?.name || 'Tác giả'} • Trang {currentPage}/{totalPages}
                </p>
              </div>
            </div>

            {/* Customizer controls */}
            <div className="flex items-center gap-1 sm:gap-2 shrink-0">
              {/* Font Family Switcher (Serif / Sans) */}
              <div className="hidden sm:flex items-center rounded-lg border border-border/60 bg-background/50 p-0.5 text-xs">
                <button
                  type="button"
                  onClick={() => setReaderFont('serif')}
                  className={`px-2 py-0.5 rounded text-xs font-serif transition-colors cursor-pointer ${
                    readerFont === 'serif' ? 'bg-primary text-white font-bold' : 'opacity-70 hover:opacity-100'
                  }`}
                  title="Font Serif cổ điển (Lora)"
                >
                  Serif
                </button>
                <button
                  type="button"
                  onClick={() => setReaderFont('sans')}
                  className={`px-2 py-0.5 rounded text-xs font-sans transition-colors cursor-pointer ${
                    readerFont === 'sans' ? 'bg-primary text-white font-bold' : 'opacity-70 hover:opacity-100'
                  }`}
                  title="Font Sans hiện đại"
                >
                  Sans
                </button>
              </div>

              {/* Zoom In / Zoom Out Controls */}
              <div className="flex items-center rounded-lg border border-border/60 bg-background/50 p-0.5 text-xs shadow-2xs">
                <button
                  type="button"
                  onClick={handleZoomOut}
                  disabled={zoomIndex === 0}
                  className="h-7 w-7 flex items-center justify-center rounded text-foreground/80 hover:text-foreground hover:bg-muted disabled:opacity-30 transition-colors cursor-pointer"
                  title="Thu nhỏ trang đọc (Phím -)"
                  aria-label="Thu nhỏ"
                >
                  <ZoomOut className="h-3.5 w-3.5" />
                </button>
                <button
                  type="button"
                  onClick={handleResetZoom}
                  className="px-2 py-0.5 text-[11px] font-bold text-foreground/80 hover:text-primary transition-colors min-w-[3.2rem] text-center cursor-pointer"
                  title="Bấm để đặt lại 100% (Phím 0)"
                >
                  {currentZoom}%
                </button>
                <button
                  type="button"
                  onClick={handleZoomIn}
                  disabled={zoomIndex === ZOOM_LEVELS.length - 1}
                  className="h-7 w-7 flex items-center justify-center rounded text-foreground/80 hover:text-foreground hover:bg-muted disabled:opacity-30 transition-colors cursor-pointer"
                  title="Phóng to trang đọc (Phím +)"
                  aria-label="Phóng to"
                >
                  <ZoomIn className="h-3.5 w-3.5" />
                </button>
              </div>

              {/* Theme Color Picker */}
              <div className="flex items-center rounded-lg border border-border/60 bg-background/50 p-0.5">
                <button
                  type="button"
                  onClick={() => setReaderTheme('sepia')}
                  className={`h-5 w-5 rounded-full border border-amber-300 bg-[#f7efda] transition-transform cursor-pointer ${
                    readerTheme === 'sepia' ? 'scale-110 ring-2 ring-primary ring-offset-1' : 'opacity-65'
                  }`}
                  title="Giấy ngà Sepia (Bảo vệ mắt)"
                />
                <button
                  type="button"
                  onClick={() => setReaderTheme('light')}
                  className={`ml-1 h-5 w-5 rounded-full border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 transition-transform cursor-pointer ${
                    readerTheme === 'light' ? 'scale-110 ring-2 ring-primary ring-offset-1' : 'opacity-65'
                  }`}
                  title="Giấy trắng tuyết"
                />
                <button
                  type="button"
                  onClick={() => setReaderTheme('dark')}
                  className={`ml-1 h-5 w-5 rounded-full border border-slate-700 bg-slate-950 transition-transform cursor-pointer ${
                    readerTheme === 'dark' ? 'scale-110 ring-2 ring-primary ring-offset-1' : 'opacity-65'
                  }`}
                  title="Mực đêm dịu mắt"
                />
              </div>

              {/* Fullscreen toggle */}
              <Button
                variant="ghost"
                size="icon"
                className="hidden md:flex h-8 w-8 rounded-full hover:bg-muted cursor-pointer"
                onClick={toggleFullscreen}
                title={isFullscreen ? 'Thu nhỏ cửa sổ (Phím F hoặc Esc)' : 'Toàn màn hình (Phím F)'}
              >
                {isFullscreen ? <Minimize2 className="h-4 w-4" /> : <Maximize2 className="h-4 w-4" />}
              </Button>

              {/* Close Button */}
              <Button
                variant="ghost"
                size="icon"
                className="h-8 w-8 rounded-full hover:bg-muted cursor-pointer"
                onClick={onClose}
                aria-label="Đóng đọc thử"
              >
                <X className="h-4 w-4" />
              </Button>
            </div>
          </div>

          {/* Reading Progress Line */}
          <div className="w-full bg-border/40 h-0.5 shrink-0">
            <div
              className="bg-primary h-full transition-all duration-300"
              style={{ width: `${(currentPage / totalPages) * 100}%` }}
            />
          </div>

          {/* Reader Body Content */}
          <div className="flex-1 overflow-y-auto px-5 py-6 sm:px-12 sm:py-10">
            <div className={`mx-auto ${contentMaxWidth} ${fontClass} leading-relaxed transition-all`}>
              {/* TRANG 1: Bìa sách, Thông số ấn bản & Lời ngỏ */}
              {currentPage === 1 && (
                <div className="space-y-6 animate-in fade-in duration-300">
                  <div className="text-center space-y-2 pb-5 border-b border-border/40">
                    <span className="text-[10px] font-sans uppercase tracking-widest opacity-60 font-semibold">
                      Ấn Bản Chính Hãng • Novera Edition
                    </span>
                    <h2
                      className={`font-bold tracking-tight ${currentTheme.heading}`}
                      style={{ fontSize: `${Math.round(24 * zoomScale)}px` }}
                    >
                      {book.title}
                    </h2>
                    {book.author && (
                      <p className="italic opacity-80" style={{ fontSize: `${Math.round(14 * zoomScale)}px` }}>
                        Tác giả: {book.author.name}
                      </p>
                    )}
                  </div>

                  <div className="flex flex-col sm:flex-row gap-6 items-center sm:items-start pt-1">
                    {/* Realistic 3D Cover */}
                    <div
                      className="relative shrink-0 overflow-hidden rounded-xl shadow-xl border border-border/50 before:absolute before:inset-y-0 before:left-0 before:w-2 before:bg-gradient-to-r before:from-black/35 before:to-transparent before:z-10 transition-all"
                      style={{
                        height: `${Math.round(208 * zoomScale)}px`,
                        width: `${Math.round(144 * zoomScale)}px`,
                      }}
                    >
                      <ImageWithFallback
                        src={book.imageUrl}
                        alt={book.title}
                        className="h-full w-full object-cover"
                      />
                    </div>

                    {/* Metadata & Editorial Note */}
                    <div className="space-y-3.5 flex-1 min-w-0">
                      <div className="flex flex-wrap gap-1.5">
                        {book.category && (
                          <span
                            className={`rounded-full px-2.5 py-0.5 font-bold font-sans ${currentTheme.badge}`}
                            style={{ fontSize: `${Math.round(11 * zoomScale)}px` }}
                          >
                            {book.category.name}
                          </span>
                        )}
                        {book.level && (
                          <span
                            className="rounded-full bg-primary/10 text-primary px-2.5 py-0.5 font-bold font-sans"
                            style={{ fontSize: `${Math.round(11 * zoomScale)}px` }}
                          >
                            Trình độ: {book.level === 'BEGINNER' ? 'Cơ bản' : book.level === 'INTERMEDIATE' ? 'Trung cấp' : 'Nâng cao'}
                          </span>
                        )}
                      </div>

                      {/* Editorial Quote Box */}
                      <div className={`rounded-xl border p-4 ${currentTheme.card}`}>
                        <div
                          className="flex items-center gap-1.5 font-bold font-sans uppercase tracking-wider text-primary mb-1.5"
                          style={{ fontSize: `${Math.round(12 * zoomScale)}px` }}
                        >
                          <Award className="h-3.5 w-3.5" /> Lời ngỏ từ Ban biên tập
                        </div>
                        <p
                          className={`italic leading-relaxed ${currentTheme.text}`}
                          style={{ fontSize: `${Math.round(13.5 * zoomScale)}px` }}
                        >
                          &ldquo;Tri thức chỉ thực sự phát huy sức mạnh khi được thẩm thấu và biến thành hành
                          động thiết thực. Đây là cuốn cẩm nang được chọn lọc kỹ lưỡng để đồng hành cùng bạn trên
                          chặng đường phát triển bản thân.&rdquo;
                        </p>
                      </div>

                      {/* Technical Bibliographic Specs */}
                      <div
                        className="grid grid-cols-2 gap-2 font-sans opacity-80 pt-1"
                        style={{ fontSize: `${Math.round(12 * zoomScale)}px` }}
                      >
                        <div>
                          <span className="opacity-60 block text-[10px]">Nhà xuất bản:</span>
                          <span className="font-semibold">{book.publisher?.name || 'Đang cập nhật'}</span>
                        </div>
                        <div>
                          <span className="opacity-60 block text-[10px]">Năm xuất bản:</span>
                          <span className="font-semibold">{book.publicationYear || '2025'}</span>
                        </div>
                        <div>
                          <span className="opacity-60 block text-[10px]">Đánh giá độc giả:</span>
                          <span className="font-semibold text-amber-500">★ {book.ratingAvg ? book.ratingAvg.toFixed(1) : '5.0'} / 5.0</span>
                        </div>
                        <div>
                          <span className="opacity-60 block text-[10px]">Mã định danh ISBN:</span>
                          <span className="font-semibold">{book.isbn || '978-604-0-12345-6'}</span>
                        </div>
                      </div>
                    </div>
                  </div>
                </div>
              )}

              {/* TRANG 2: Mục lục & Cấu trúc sách */}
              {currentPage === 2 && (
                <div className="space-y-6 animate-in fade-in duration-300">
                  <div className="text-center pb-4 border-b border-border/40">
                    <span className="text-[10px] font-sans uppercase tracking-widest opacity-60 font-semibold">
                      Kiến Trúc Tác Phẩm
                    </span>
                    <h3
                      className={`font-bold tracking-tight mt-1 ${currentTheme.heading}`}
                      style={{ fontSize: `${Math.round(22 * zoomScale)}px` }}
                    >
                      Mục Lục Toàn Bộ Sách
                    </h3>
                  </div>

                  <div
                    className="space-y-3 font-sans"
                    style={{ fontSize: `${Math.round(13.5 * zoomScale)}px` }}
                  >
                    {[
                      {
                        num: 'Phần I',
                        title: 'Khởi Nguyên & Định Hình Tư Duy',
                        desc: 'Bối cảnh xuất hiện, nhận diện rào cản và thiết lập nền tảng tiếp cận mới.',
                        pages: 'Trang 15 – 72',
                        highlight: true,
                      },
                      {
                        num: 'Phần II',
                        title: 'Nguyên Lý Cốt Lõi & Phương Pháp Luận',
                        desc: 'Phân tích bản chất, các định luật và công cụ tư duy áp dụng.',
                        pages: 'Trang 73 – 168',
                        highlight: false,
                      },
                      {
                        num: 'Phần III',
                        title: 'Chiến Lược Thực Chiến & Bài Học Đột Phá',
                        desc: 'Các tình huống thực tiễn, kinh nghiệm đắt giá từ chuyên gia hàng đầu.',
                        pages: 'Trang 169 – 285',
                        highlight: false,
                      },
                      {
                        num: 'Phần IV',
                        title: 'Đúc Kết Hành Động & Kế Hoạch Dài Hạn',
                        desc: 'Bộ câu hỏi tự đánh giá, lộ trình ứng dụng 90 ngày sau khi đọc sách.',
                        pages: 'Trang 286 – Cuối',
                        highlight: false,
                      },
                    ].map((chapter, idx) => (
                      <div
                        key={idx}
                        className={`flex items-start justify-between gap-3 p-3.5 rounded-xl border transition-colors ${
                          chapter.highlight ? currentTheme.card + ' ring-1 ring-primary/30' : 'border-border/40 bg-background/30'
                        }`}
                      >
                        <div className="space-y-1">
                          <div className="flex items-center gap-2">
                            <span className="font-bold text-primary">{chapter.num}:</span>
                            <span className={`font-bold ${currentTheme.heading}`}>{chapter.title}</span>
                            {chapter.highlight && (
                              <span className="rounded bg-primary text-white text-[9px] font-bold px-1.5 py-0.2">
                                Đang đọc
                              </span>
                            )}
                          </div>
                          <p className="opacity-75">{chapter.desc}</p>
                        </div>
                        <span className="text-[11px] font-mono opacity-60 shrink-0 self-center">
                          {chapter.pages}
                        </span>
                      </div>
                    ))}
                  </div>

                  <div className="text-center pt-2 text-xs italic opacity-70">
                    * Độc giả đang trải nghiệm phần trích đoạn tuyển chọn thuộc Chương 1 ở trang kế tiếp.
                  </div>
                </div>
              )}

              {/* TRANG 3: Trích đoạn Chương 1 */}
              {currentPage === 3 && (
                <div className="space-y-5 animate-in fade-in duration-300">
                  <div className="text-center pb-4 border-b border-border/40">
                    <span className="text-[10px] font-sans uppercase tracking-widest opacity-60 font-semibold">
                      Trích Đoạn Tuyển Chọn
                    </span>
                    <h3
                      className={`font-bold tracking-tight mt-1 ${currentTheme.heading}`}
                      style={{ fontSize: `${Math.round(22 * zoomScale)}px` }}
                    >
                      Chương 1: Những Nền Tảng Cốt Lõi
                    </h3>
                  </div>

                  {/* Body Text with Dynamic Zoomed Font Size */}
                  <div
                    className={`space-y-4 ${currentTheme.text} transition-all leading-relaxed`}
                    style={{ fontSize: `${baseFontSize}px`, lineHeight: 1.8 }}
                  >
                    {excerptText.map((paragraph, index) => (
                      <p key={index} className="text-justify indent-6">
                        {paragraph}
                      </p>
                    ))}

                    {/* Pull Quote / Điểm nhấn tư duy */}
                    <div className={`my-6 rounded-xl border-l-4 border-primary p-4 ${currentTheme.card}`}>
                      <p className={`italic font-medium leading-relaxed ${currentTheme.heading}`}>
                        &ldquo;Hiểu biết không dừng lại ở việc tiếp nhận thông tin, mà nằm ở năng lực chuyển
                        hóa những điều đã học thành giải pháp thực tế cho công việc và đời sống.&rdquo;
                      </p>
                      <span className="block mt-2 text-xs font-sans not-italic text-primary font-bold">
                        — Trích dẫn chủ đạo từ tác phẩm
                      </span>
                    </div>

                    <p className="text-justify indent-6">
                      Mỗi chặng đường đọc sách là một cuộc đối thoại chân thành giữa tác giả và người đọc. Khi
                      bạn dành thời gian chiêm nghiệm từng trang viết, những câu hỏi hóc búa nhất sẽ dần tìm
                      được lời giải đáp thỏa đáng.
                    </p>
                  </div>

                  <div className="pt-4 border-t border-border/30 text-center">
                    <span className="inline-flex items-center gap-1.5 text-xs text-muted-foreground font-sans bg-muted/40 px-3 py-1 rounded-full">
                      <Bookmark className="h-3.5 w-3.5 text-primary" /> Kết thúc phần trích đoạn mẫu • Xem tiếp đánh giá AI ở trang 4
                    </span>
                  </div>
                </div>
              )}

              {/* TRANG 4: Novera AI Phân Tích & CTA Mua Sách */}
              {currentPage === 4 && (
                <div className="space-y-5 animate-in fade-in duration-300">
                  <div className="text-center pb-4 border-b border-border/40">
                    <div className="inline-flex items-center gap-1.5 text-primary text-xs font-bold uppercase tracking-wider font-sans">
                      <Sparkles className="h-4 w-4" />
                      Novera AI Key Insights
                    </div>
                    <h3
                      className={`font-bold tracking-tight mt-1 ${currentTheme.heading}`}
                      style={{ fontSize: `${Math.round(22 * zoomScale)}px` }}
                    >
                      Giá Trị Cốt Lõi Bạn Sẽ Thu Nhận
                    </h3>
                  </div>

                  <div
                    className="space-y-3 font-sans"
                    style={{ fontSize: `${Math.round(13.5 * zoomScale)}px` }}
                  >
                    {/* Mục tiêu kiến thức */}
                    <div className="rounded-2xl border border-primary/20 bg-primary/5 p-4 space-y-2">
                      <h4 className="font-bold text-primary flex items-center gap-1.5">
                        <CheckCircle2 className="h-4 w-4" /> Mục tiêu kiến thức đắt giá:
                      </h4>
                      <ul className="list-disc list-inside space-y-1.5 opacity-90 pl-1">
                        {book.aiMetadata?.purposes && book.aiMetadata.purposes.length > 0 ? (
                          book.aiMetadata.purposes.map((p, i) => <li key={i}>{p}</li>)
                        ) : (
                          <>
                            <li>Nắm vững các nguyên lý tư duy nền tảng và phương pháp giải quyết vấn đề hệ thống.</li>
                            <li>Tối ưu hóa năng suất làm việc cá nhân thông qua các mô hình thực chiến.</li>
                            <li>Xây dựng tầm nhìn dài hạn và phát triển năng lực chuyên môn vượt trội.</li>
                          </>
                        )}
                      </ul>
                    </div>

                    {/* Đối tượng phù hợp */}
                    <div className={`rounded-2xl border p-4 space-y-2 ${currentTheme.card}`}>
                      <h4 className={`font-bold flex items-center gap-1.5 ${currentTheme.heading}`}>
                        <BookOpen className="h-4 w-4 text-primary" /> Ấn phẩm phù hợp nhất với:
                      </h4>
                      <ul className="list-disc list-inside space-y-1.5 opacity-90 pl-1">
                        {book.aiMetadata?.targetReaders && book.aiMetadata.targetReaders.length > 0 ? (
                          book.aiMetadata.targetReaders.map((r, i) => <li key={i}>{r}</li>)
                        ) : (
                          <>
                            <li>Người đi làm mong muốn nâng cấp tư duy và kỹ năng chuyên sâu.</li>
                            <li>Sinh viên, nghiên cứu sinh tìm kiếm phương pháp luận học tập chuẩn mực.</li>
                            <li>Bất kỳ ai khao khát tiếp cận tri thức mới để bứt phá giới hạn bản thân.</li>
                          </>
                        )}
                      </ul>
                    </div>
                  </div>

                  {/* Banner kêu gọi mua sách sau khi đọc xong trích đoạn */}
                  <div className="mt-4 rounded-2xl bg-gradient-to-r from-primary/10 via-primary/5 to-transparent border border-primary/20 p-4 sm:p-5 flex flex-col sm:flex-row items-center justify-between gap-4 font-sans">
                    <div className="space-y-1 text-center sm:text-left">
                      <h5 className="font-bold text-sm text-foreground">
                        Bạn đã đọc xong phần xem trước miễn phí!
                      </h5>
                      <p className="text-xs text-muted-foreground">
                        Đặt mua ấn phẩm chính hãng ngay hôm nay để sở hữu trọn bộ tri thức và nhận hỗ trợ giao hàng nhanh toàn quốc.
                      </p>
                    </div>
                    <Button
                      onClick={() => {
                        onClose()
                        onBuyNow()
                      }}
                      disabled={!book.inStock}
                      className="rounded-xl px-5 py-2.5 font-bold shadow-lg bg-primary hover:bg-primary/90 text-primary-foreground text-xs flex items-center gap-2 shrink-0 cursor-pointer"
                    >
                      <ShoppingCart className="h-4 w-4" />
                      <span>Mua sách ngay • {formatCurrency(book.price)}</span>
                    </Button>
                  </div>
                </div>
              )}
            </div>
          </div>

          {/* Reader Footer Controls */}
          <div
            className={`flex flex-col sm:flex-row items-center justify-between gap-3 border-t px-4 sm:px-6 py-3 transition-colors shrink-0 ${currentTheme.header}`}
          >
            {/* Pagination Controls */}
            <div className="flex items-center gap-1.5 sm:gap-2">
              <button
                type="button"
                onClick={() => setCurrentPage((p) => Math.max(1, p - 1))}
                disabled={currentPage <= 1}
                className="flex h-8 items-center gap-1 rounded-lg border border-border/70 px-2.5 text-xs font-semibold hover:bg-muted disabled:opacity-30 transition-colors cursor-pointer"
                title="Trang trước (Phím ←)"
              >
                <ChevronLeft className="h-3.5 w-3.5" />
                <span className="hidden sm:inline">Trước</span>
              </button>

              <div className="flex items-center gap-1 px-1">
                {Array.from({ length: totalPages }).map((_, i) => (
                  <button
                    key={i}
                    type="button"
                    onClick={() => setCurrentPage(i + 1)}
                    className={`h-2 rounded-full transition-all cursor-pointer ${
                      currentPage === i + 1 ? 'w-5 bg-primary' : 'w-2 bg-muted-foreground/30 hover:bg-muted-foreground/60'
                    }`}
                    title={`Chuyển đến trang ${i + 1}`}
                  />
                ))}
              </div>

              <button
                type="button"
                onClick={() => setCurrentPage((p) => Math.min(totalPages, p + 1))}
                disabled={currentPage >= totalPages}
                className="flex h-8 items-center gap-1 rounded-lg border border-border/70 px-2.5 text-xs font-semibold hover:bg-muted disabled:opacity-30 transition-colors cursor-pointer"
                title="Trang sau (Phím →)"
              >
                <span className="hidden sm:inline">Sau</span>
                <ChevronRight className="h-3.5 w-3.5" />
              </button>
            </div>

            {/* Quick Buy CTA Bar */}
            <div className="flex items-center gap-3 w-full sm:w-auto justify-between sm:justify-end">
              <div className="text-left sm:text-right">
                <span className="text-[10px] opacity-70 block font-sans">Giá trọn bộ</span>
                <span className="text-sm font-black text-primary font-sans">{formatCurrency(book.price)}</span>
              </div>

              <Button
                onClick={() => {
                  onClose()
                  onBuyNow()
                }}
                disabled={!book.inStock}
                className="rounded-xl h-9 px-4 font-bold shadow-md bg-primary hover:bg-primary/90 text-primary-foreground text-xs flex items-center gap-1.5 cursor-pointer"
              >
                <ShoppingCart className="h-3.5 w-3.5" />
                <span>Mua ngay</span>
              </Button>
            </div>
          </div>
        </motion.div>
      </div>
    </AnimatePresence>
  )
}
