import { useEffect, useRef, useState } from 'react'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Check, Loader2, Search, X } from 'lucide-react'
import { booksApi } from '@/api/books.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { formatCurrency } from '@/lib/format.ts'
import { cn } from '@/lib/utils.ts'
import { ImageWithFallback } from '@/features/shared/ui/ImageWithFallback.tsx'
import type { BookListResponse } from '@/types/catalog.ts'

interface BookSelectProps {
  value: string
  onChange: (bookId: string, book?: BookListResponse) => void
  placeholder?: string
  className?: string
}

/**
 * Combobox chọn sách có tìm kiếm live (docs 05 §5): debounce 250ms gọi /books?q=
 * tối đa 6 kết quả, chọn 1 cuốn để lấy {@code bookId} (thay vì nhập UUID thủ công).
 */
export function BookSelect({
  value,
  onChange,
  placeholder = 'Tìm và chọn sách…',
  className,
}: BookSelectProps) {
  const containerRef = useRef<HTMLDivElement>(null)
  const [search, setSearch] = useState('')
  const [debounced, setDebounced] = useState('')
  const [open, setOpen] = useState(false)
  const [highlightIndex, setHighlightIndex] = useState(-1)
  const [selected, setSelected] = useState<BookListResponse | null>(null)

  useEffect(() => {
    const timer = window.setTimeout(() => setDebounced(search), 250)
    return () => window.clearTimeout(timer)
  }, [search])

  // Bỏ chọn khi parent reset (vd: sau khi upload thành công).
  useEffect(() => {
    if (value === '') setSelected(null)
  }, [value])

  const trimmed = search.trim()
  const shouldQuery = debounced.trim().length >= 2

  const results = useQuery({
    queryKey: queryKeys.books({ q: shouldQuery ? debounced.trim() : '__none__', page: 1, size: 6 }),
    queryFn: () => booksApi.browse({ q: debounced.trim(), page: 1, size: 6 }),
    enabled: shouldQuery,
    placeholderData: keepPreviousData,
  })

  const items = results.data?.items ?? []

  useEffect(() => {
    const handlePointerDown = (event: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setOpen(false)
      }
    }
    document.addEventListener('pointerdown', handlePointerDown)
    return () => document.removeEventListener('pointerdown', handlePointerDown)
  }, [])

  const pickBook = (book: BookListResponse) => {
    setSelected(book)
    onChange(book.id, book)
    setSearch('')
    setDebounced('')
    setOpen(false)
    setHighlightIndex(-1)
  }

  const clearSelection = () => {
    setSelected(null)
    onChange('')
    setSearch('')
    setDebounced('')
    setOpen(false)
    setHighlightIndex(-1)
  }

  const handleKeyDown = (event: React.KeyboardEvent<HTMLInputElement>) => {
    if (event.key === 'ArrowDown') {
      event.preventDefault()
      if (items.length > 0) setHighlightIndex((prev) => (prev + 1) % items.length)
    } else if (event.key === 'ArrowUp') {
      event.preventDefault()
      if (items.length > 0) setHighlightIndex((prev) => (prev <= 0 ? items.length - 1 : prev - 1))
    } else if (event.key === 'Escape') {
      setOpen(false)
    } else if (event.key === 'Enter') {
      event.preventDefault()
      if (highlightIndex >= 0 && highlightIndex < items.length) pickBook(items[highlightIndex])
    }
  }

  const showDropdown = open && trimmed.length >= 2

  return (
    <div ref={containerRef} className={cn('relative', className)}>
      <div className="flex h-9 w-full items-center gap-2 rounded-md border border-input bg-background px-3 text-sm focus-within:border-ring">
        <Search className="h-4 w-4 shrink-0 text-muted-foreground" aria-hidden="true" />
        <input
          type="text"
          value={search}
          onChange={(e) => {
            setSearch(e.target.value)
            setOpen(true)
          }}
          onFocus={() => setOpen(true)}
          onKeyDown={handleKeyDown}
          placeholder={selected ? selected.title : placeholder}
          aria-label="Chọn sách"
          className="w-full min-w-0 bg-transparent text-sm text-foreground placeholder:text-muted-foreground outline-none"
        />
        {selected && (
          <button
            type="button"
            onClick={clearSelection}
            className="shrink-0 rounded p-0.5 text-muted-foreground hover:text-destructive"
            title="Bỏ chọn sách"
          >
            <X className="h-4 w-4" />
          </button>
        )}
      </div>

      {selected && (
        <div className="mt-1.5 flex items-center gap-2.5 rounded-md border border-primary/30 bg-primary/5 px-2 py-1.5">
          <div className="h-9 w-6 shrink-0 overflow-hidden rounded border bg-muted">
            <ImageWithFallback
              src={selected.imageUrl}
              alt={selected.title}
              className="h-full w-full object-cover"
            />
          </div>
          <div className="min-w-0 flex-1">
            <p className="truncate text-xs font-semibold text-foreground">{selected.title}</p>
            <p className="truncate text-[11px] text-muted-foreground">
              {selected.author?.name ?? 'Tác giả'} · {formatCurrency(selected.price)}
            </p>
          </div>
          <Check className="h-3.5 w-3.5 shrink-0 text-emerald-600" aria-hidden="true" />
        </div>
      )}

      {showDropdown && (
        <div className="absolute left-0 right-0 top-full z-50 mt-1.5 overflow-hidden rounded-xl border border-border/80 bg-popover text-popover-foreground shadow-2xl">
          <p className="px-3 pt-2.5 pb-1 text-[10px] font-bold uppercase tracking-wider text-muted-foreground">
            Chọn sách
          </p>

          {results.isFetching && items.length === 0 ? (
            <div className="flex items-center gap-2 px-4 py-3 text-xs text-muted-foreground">
              <Loader2 className="h-3.5 w-3.5 animate-spin" /> Đang tìm sách phù hợp…
            </div>
          ) : items.length === 0 ? (
            <p className="px-4 py-3 text-xs text-muted-foreground">
              Không tìm thấy sách phù hợp với "{debounced.trim()}".
            </p>
          ) : (
            <ul className="max-h-72 overflow-y-auto p-1.5">
              {items.map((book, index) => (
                <li key={book.id}>
                  <button
                    type="button"
                    onClick={() => pickBook(book)}
                    onMouseEnter={() => setHighlightIndex(index)}
                    className={cn(
                      'flex w-full items-center gap-3 rounded-lg px-2.5 py-2 text-left transition-colors',
                      index === highlightIndex ? 'bg-primary/10 text-primary' : 'hover:bg-muted/60',
                    )}
                  >
                    <div className="h-11 w-8 shrink-0 overflow-hidden rounded border bg-muted">
                      <ImageWithFallback
                        src={book.imageUrl}
                        alt={book.title}
                        className="h-full w-full object-cover"
                      />
                    </div>
                    <div className="min-w-0 flex-1">
                      <p className="truncate text-sm font-semibold text-foreground">{book.title}</p>
                      <p className="truncate text-[11px] text-muted-foreground">
                        {book.author?.name ?? 'Tác giả'} · {formatCurrency(book.price)}
                      </p>
                    </div>
                    <span className="shrink-0 rounded-full bg-emerald-100 dark:bg-emerald-950 text-emerald-700 dark:text-emerald-300 text-[10px] font-bold px-1.5 py-0.5">
                      {book.inStock ? 'Còn hàng' : 'Hết hàng'}
                    </span>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </div>
      )}
    </div>
  )
}