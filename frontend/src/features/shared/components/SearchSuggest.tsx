import { useEffect, useRef, useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { ArrowUpRight, Loader2, Search } from 'lucide-react'
import { booksApi } from '@/api/books.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { formatCurrency } from '@/lib/format.ts'
import { Button } from '@/features/shared/ui/Button.tsx'
import { MicButton } from '@/features/shared/ui/MicButton.tsx'
import { ImageWithFallback } from '@/features/shared/ui/ImageWithFallback.tsx'
import { cn } from '@/lib/utils.ts'
import type { BookSuggestion } from '@/types/catalog.ts'

interface SearchSuggestProps {
  onSubmit: (query: string) => void
  placeholder?: string
  variant?: 'header' | 'hero'
  className?: string
  /** Từ khoá hiện sẵn trong ô khi mount (vd: đang ở /search?q=python) — tránh ô trống lạc nhịp. */
  defaultValue?: string
}

/**
 * Ô tìm kiếm có gợi ý trực tiếp theo từ khoá (search-as-you-type, docs 05 §5):
 * - Debounce 250ms, gọi GET /books/suggest (khớp tiền tố/chuỗi con, không dấu)
 *   → gõ "py" đã gợi ý "Python".
 * - Dropdown gồm chip từ khoá (TOPIC, chọn là tìm textbooks theo keyword) và sách
 *   (BOOK, bìa + tên + tác giả + giá), chọn vào trang sách.
 * - Hỗ trợ bàn phím (↑/↓/Enter/Escape), đóng khi click ngoài.
 * - Variant 'hero' kèm nút "Tìm sách" cho banner trang chủ.
 */
export function SearchSuggest({
  onSubmit,
  placeholder = 'Tìm kiếm sách…',
  variant = 'header',
  className,
  defaultValue = '',
}: SearchSuggestProps) {
  const navigate = useNavigate()
  const containerRef = useRef<HTMLDivElement>(null)
  const [value, setValue] = useState(defaultValue)
  const [debounced, setDebounced] = useState(defaultValue)
  const [open, setOpen] = useState(false)
  const [highlightIndex, setHighlightIndex] = useState(-1)

  const handleVoiceTranscript = (text: string) => {
    setValue(text)
    setDebounced(text)
    setOpen(true)
  }

  useEffect(() => {
    const timer = window.setTimeout(() => setDebounced(value), 250)
    return () => window.clearTimeout(timer)
  }, [value])

  const trimmed = value.trim()
  const shouldQuery = debounced.trim().length >= 2

  const suggestions = useQuery({
    queryKey: queryKeys.bookSuggest(shouldQuery ? debounced.trim() : '__none__'),
    queryFn: () => booksApi.suggest(debounced.trim(), 8),
    enabled: shouldQuery,
    placeholderData: keepPreviousData,
  })

  const rows: BookSuggestion[] = suggestions.data?.suggestions ?? []
  const topicCount = rows.filter((row) => row.type === 'TOPIC').length

  useEffect(() => {
    if (!open) setHighlightIndex(-1)
  }, [open])

  useEffect(() => {
    const handlePointerDown = (event: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setOpen(false)
      }
    }
    document.addEventListener('pointerdown', handlePointerDown)
    return () => document.removeEventListener('pointerdown', handlePointerDown)
  }, [])

  const closeAndClear = () => {
    setOpen(false)
    setValue('')
    setDebounced('')
    setHighlightIndex(-1)
  }

  const goToBook = (book: { slug: string | null; bookId: string | null }) => {
    navigate(`/books/${book.slug || book.bookId}`)
    closeAndClear()
  }

  const runRow = (row: BookSuggestion) => {
    if (row.type === 'BOOK') {
      goToBook(row)
    } else {
      closeAndClear()
      onSubmit(row.value)
    }
  }

  const handleFormSubmit = (event: FormEvent) => {
    event.preventDefault()
    if (highlightIndex >= 0 && highlightIndex < rows.length) {
      runRow(rows[highlightIndex])
      return
    }
    closeAndClear()
    onSubmit(trimmed)
  }

  const handleKeyDown = (event: React.KeyboardEvent<HTMLInputElement>) => {
    if (event.key === 'ArrowDown') {
      event.preventDefault()
      if (rows.length > 0) setHighlightIndex((prev) => (prev + 1) % rows.length)
    } else if (event.key === 'ArrowUp') {
      event.preventDefault()
      if (rows.length > 0) setHighlightIndex((prev) => (prev <= 0 ? rows.length - 1 : prev - 1))
    } else if (event.key === 'Escape') {
      setOpen(false)
    }
  }

  const showDropdown = open && trimmed.length >= 2

  return (
    <div ref={containerRef} className={cn('relative', className)}>
      <form
        onSubmit={handleFormSubmit}
        role="search"
        className={cn(
          'flex items-center gap-2',
          variant === 'hero'
            ? 'flex-col sm:flex-row rounded-2xl bg-card p-2 border border-border/80 shadow-md'
            : 'relative',
          variant === 'header' &&
            'rounded-full bg-muted/50 border border-border/70 focus-within:bg-background transition-all',
        )}
      >
        <div className={cn('relative flex-1 min-w-0', variant === 'hero' && 'w-full')}>
          <Search
            className={cn(
              'pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 h-4 w-4 text-muted-foreground',
              variant === 'hero' && 'h-4 w-4',
            )}
            aria-hidden="true"
          />
          <input
            type="text"
            value={value}
            onChange={(e) => {
              setValue(e.target.value)
              setOpen(true)
            }}
            onFocus={() => setOpen(true)}
            onKeyDown={handleKeyDown}
            placeholder={placeholder}
            aria-label="Tìm kiếm sách"
            autoComplete="off"
            className={cn(
              'w-full rounded-xl bg-transparent text-sm text-foreground placeholder:text-muted-foreground outline-none',
              variant === 'header' && 'h-10 pl-10 pr-4 rounded-full',
              variant === 'hero' && 'h-11 pl-10 border-0 shadow-none focus-visible:ring-0',
            )}
          />
        </div>

        <MicButton onTranscript={handleVoiceTranscript} className="rounded-full" title="Tìm sách bằng giọng nói" />

        {variant === 'hero' && (
          <Button type="submit" size="default" className="w-full sm:w-auto h-11 px-6 rounded-xl font-semibold shadow-sm">
            Tìm sách
          </Button>
        )}
      </form>

      {/* Dropdown gợi ý */}
      {showDropdown && (
        <div className="absolute left-0 right-0 top-full mt-1.5 z-50 overflow-hidden rounded-2xl border border-border/80 bg-popover text-popover-foreground shadow-2xl">
          {suggestions.isFetching && rows.length === 0 ? (
            <div className="flex items-center gap-2 px-4 py-3 text-xs text-muted-foreground">
              <Loader2 className="h-3.5 w-3.5 animate-spin" /> Đang tìm sách phù hợp…
            </div>
          ) : rows.length === 0 ? (
            <div className="px-4 py-3 text-xs text-muted-foreground">
              Không tìm thấy sách phù hợp với "{debounced.trim()}". Thử gõ tiền tố như "py" cho Python…
            </div>
          ) : (
            <div className="max-h-80 overflow-y-auto p-1.5">
              {topicCount > 0 && (
                <p className="px-2.5 pt-1.5 pb-1 text-[10px] font-bold uppercase tracking-wider text-muted-foreground">
                  Gợi ý từ khoá
                </p>
              )}
              <ul>
                {rows.slice(0, topicCount).map((row, index) => (
                  <li key={`topic-${row.label}`}>
                    <button
                      type="button"
                      onClick={() => runRow(row)}
                      onMouseEnter={() => setHighlightIndex(index)}
                      className={cn(
                        'flex w-full items-center gap-2 rounded-xl px-2.5 py-1.5 text-left transition-colors',
                        index === highlightIndex ? 'bg-primary/10 text-primary' : 'hover:bg-muted/60',
                      )}
                    >
                      <span className="min-w-0 flex-1 text-sm font-medium text-foreground">
                        {row.label}
                        <span className="ml-1.5 text-[11px] font-normal text-muted-foreground">
                          ({row.count ?? 0} cuốn)
                        </span>
                      </span>
                      <ArrowUpRight className="h-3.5 w-3.5 shrink-0 text-muted-foreground/60" />
                    </button>
                  </li>
                ))}
              </ul>

              {rows.length - topicCount > 0 && (
                <p className="px-2.5 pt-2 pb-1 text-[10px] font-bold uppercase tracking-wider text-muted-foreground">
                  Gợi ý sách
                </p>
              )}
              <ul>
                {rows.slice(topicCount).map((row, relative) => {
                  const index = topicCount + relative
                  return (
                    <li key={`book-${row.bookId ?? row.label}`}>
                      <button
                        type="button"
                        onClick={() => runRow(row)}
                        onMouseEnter={() => setHighlightIndex(index)}
                        className={cn(
                          'flex w-full items-center gap-3 rounded-xl px-2.5 py-2 text-left transition-colors',
                          index === highlightIndex ? 'bg-primary/10 text-primary' : 'hover:bg-muted/60',
                        )}
                      >
                        <div className="h-12 w-9 shrink-0 overflow-hidden rounded border bg-muted">
                          <ImageWithFallback
                            src={row.imageUrl ?? undefined}
                            alt={row.label}
                            className="h-full w-full object-cover"
                          />
                        </div>
                        <div className="min-w-0 flex-1">
                          <p className="truncate text-sm font-semibold text-foreground">{row.label}</p>
                          <p className="truncate text-[11px] text-muted-foreground">
                            {row.authorName ?? 'Tác giả'}
                            {row.price != null ? ` · ${formatCurrency(row.price)}` : ''}
                          </p>
                        </div>
                        <ArrowUpRight className="h-3.5 w-3.5 shrink-0 text-muted-foreground/60" />
                      </button>
                    </li>
                  )
                })}
              </ul>
            </div>
          )}

          <button
            type="button"
            onClick={() => {
              closeAndClear()
              onSubmit(trimmed)
            }}
            className="block w-full border-t bg-muted/30 px-4 py-2.5 text-center text-xs font-semibold text-primary hover:bg-primary/10 transition-colors"
          >
            Xem tất cả kết quả cho "{trimmed}" &rarr;
          </button>
        </div>
      )}
    </div>
  )
}