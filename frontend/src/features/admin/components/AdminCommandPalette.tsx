/* eslint-disable react-refresh/only-export-components */
import { useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import {
  Loader2,
  Search,
  TrendingUp,
} from 'lucide-react'
import { booksApi } from '@/api/books.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { formatCurrency } from '@/lib/format.ts'
import { ImageWithFallback } from '@/features/shared/ui/ImageWithFallback.tsx'
import { ADMIN_NAV_GROUPS, ADMIN_HOME, ADMIN_QUICK_ACTIONS, type AdminNavItem } from '@/features/admin/nav.ts'
import { cn } from '@/lib/utils.ts'
import type { BookListResponse } from '@/types/catalog.ts'

/** Điều hướng nhanh luôn có sẵn trong palette — DERIVE từ sidebar, không list tay. */
const QUICK_ACTIONS: AdminNavItem[] = [
  ADMIN_HOME,
  ...ADMIN_NAV_GROUPS.flatMap((group) => group.items),
  ...ADMIN_QUICK_ACTIONS,
]

type PaletteEntry = AdminNavItem | { book: BookListResponse }

export function isBookEntry(entry: PaletteEntry): entry is { book: BookListResponse } {
  return 'book' in entry
}

/**
 * Command Palette (Ctrl+K / Cmd+K) — tìm sách nhanh hoặc điều hướng trang admin.
 * - Debounce 250ms, gọi /books?q= tối đa 8 kết quả, Enter/Ctrl+K/ESC thuận tiện.
 * - Chọn sách → vào trang chỉnh sửa sách; chọn hành động → vào trang tương ứng.
 */
export function AdminCommandPalette() {
  const navigate = useNavigate()
  const inputRef = useRef<HTMLInputElement>(null)
  const [open, setOpen] = useState(false)
  const [query, setQuery] = useState('')
  const [debounced, setDebounced] = useState('')
  const [highlight, setHighlight] = useState(0)

  useEffect(() => {
    const timer = window.setTimeout(() => setDebounced(query), 250)
    return () => window.clearTimeout(timer)
  }, [query])

  useEffect(() => {
    if (!open) return
    inputRef.current?.focus()
  }, [open])

  useEffect(() => {
    if (!open) return
    const onKeyDown = (event: KeyboardEvent) => {
      if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'k') {
        event.preventDefault()
        setOpen(false)
      }
    }
    document.addEventListener('keydown', onKeyDown)
    const previousOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    return () => {
      document.removeEventListener('keydown', onKeyDown)
      document.body.style.overflow = previousOverflow
    }
  }, [open])

  const trimmed = query.trim()
  const shouldSearch = debounced.trim().length >= 2

  const bookSearch = useQuery({
    queryKey: queryKeys.books({ q: shouldSearch ? debounced.trim() : '__none__', page: 1, size: 8 }),
    queryFn: () => booksApi.browse({ q: debounced.trim(), page: 1, size: 8 }),
    enabled: shouldSearch,
    placeholderData: keepPreviousData,
  })

  const filteredActions = useMemo(() => {
    const q = trimmed.toLowerCase()
    if (!q) return QUICK_ACTIONS
    return QUICK_ACTIONS.filter((action) => action.label.toLowerCase().includes(q))
  }, [trimmed])

  const entries = useMemo<PaletteEntry[]>(() => {
    const list: PaletteEntry[] = []
    for (const action of filteredActions) list.push(action)
    for (const book of bookSearch.data?.items ?? []) list.push({ book })
    return list
  }, [filteredActions, bookSearch.data])

  useEffect(() => {
    setHighlight(0)
  }, [query, open])

  const closeAndReset = () => {
    setOpen(false)
    setQuery('')
    setDebounced('')
    setHighlight(0)
  }

  const select = (index: number) => {
    const entry = entries[index]
    if (!entry) return
    if (isBookEntry(entry)) {
      navigate(`/admin/books?compose=${entry.book.id}`)
    } else {
      navigate(entry.to)
    }
    closeAndReset()
  }

  const handleKeyDown = (event: React.KeyboardEvent<HTMLInputElement>) => {
    if (event.key === 'ArrowDown') {
      event.preventDefault()
      if (entries.length > 0) setHighlight((prev) => (prev + 1) % entries.length)
    } else if (event.key === 'ArrowUp') {
      event.preventDefault()
      if (entries.length > 0) setHighlight((prev) => (prev <= 0 ? entries.length - 1 : prev - 1))
    } else if (event.key === 'Enter') {
      event.preventDefault()
      select(highlight)
    } else if (event.key === 'Escape') {
      closeAndReset()
    }
  }

  const navCount = filteredActions.length

  return (
    <>
      {/* Trigger (giống ô tìm kiếm cũ, mở palette trên click) */}
      <button
        type="button"
        onClick={() => setOpen(true)}
        title="Mở tìm kiếm nhanh (Ctrl+K)"
        aria-label="Tìm nhanh (Ctrl+K)"
        className="relative hidden w-48 items-center gap-2 rounded-full border border-border/70 bg-muted/30 py-1.5 pl-3 pr-1.5 text-left text-xs text-muted-foreground transition-all hover:bg-muted focus:outline-hidden focus:ring-1 focus:ring-primary md:flex xl:w-64"
      >
        <Search className="h-3.5 w-3.5 shrink-0 text-muted-foreground" />
        <span className="flex-1 truncate">Tìm nhanh: sách, trang…</span>
        <kbd className="rounded-md border border-border/80 bg-background px-1.5 py-0.5 font-mono text-[10px] font-semibold text-muted-foreground shadow-2xs">
          Ctrl K
        </kbd>
      </button>

      {/* Overlay */}
      {open && (
        <div className="fixed inset-0 z-50 flex items-start justify-center px-4 pt-[14vh]">
          <div className="fixed inset-0 bg-slate-950/60" onClick={closeAndReset} aria-hidden="true" />

          <div
            role="dialog"
            aria-modal="true"
            aria-label="Tìm kiếm nhanh quản trị"
            className="relative z-10 w-full max-w-xl overflow-hidden rounded-2xl border border-border/80 bg-card text-foreground shadow-2xl"
          >
            {/* Input */}
            <div className="flex items-center gap-3 border-b border-border/70 px-4">
              <Search className="h-4 w-4 shrink-0 text-muted-foreground" />
              <input
                ref={inputRef}
                type="text"
                value={query}
                onChange={(event) => setQuery(event.target.value)}
                onKeyDown={handleKeyDown}
                placeholder="Tìm sách, mở trang quản trị…"
                aria-label="Tìm kiếm nhanh"
                className="h-12 flex-1 bg-transparent text-sm text-foreground placeholder:text-muted-foreground outline-none"
              />
              <kbd className="rounded-md border border-border/80 bg-muted/40 px-1.5 py-0.5 font-mono text-[10px] font-semibold text-muted-foreground">
                ESC
              </kbd>
            </div>

            {/* Results */}
            <div className="max-h-[55vh] overflow-y-auto p-2">
              {navCount > 0 && (
                <div className="mb-1">
                  <p className="px-2 pb-1 pt-1.5 text-[10px] font-bold uppercase tracking-wider text-muted-foreground">
                    Điều hướng nhanh
                  </p>
                  <ul className="space-y-0.5">
                    {filteredActions.map((action, index) => {
                      const Icon = action.icon
                      return (
                        <li key={action.to}>
                          <button
                            type="button"
                            onMouseEnter={() => setHighlight(index)}
                            onClick={() => select(index)}
                            className={cn(
                              'flex w-full items-center gap-2.5 rounded-xl px-2.5 py-2 text-left text-sm transition-colors',
                              highlight === index ? 'bg-primary/10 text-primary' : 'hover:bg-muted/60',
                            )}
                          >
                            <Icon className={cn('h-4 w-4 shrink-0', highlight === index ? 'text-primary' : 'text-muted-foreground')} />
                            <span className="font-medium">{action.label}</span>
                          </button>
                        </li>
                      )
                    })}
                  </ul>
                </div>
              )}

              {shouldSearch && (
                <div>
                  <p className="px-2 pb-1 pt-1.5 text-[10px] font-bold uppercase tracking-wider text-muted-foreground">
                    Kết quả sách
                  </p>
                  {bookSearch.isFetching ? (
                    <div className="flex items-center gap-2 px-4 py-3 text-xs text-muted-foreground">
                      <Loader2 className="h-3.5 w-3.5 animate-spin" /> Đang tìm sách…
                    </div>
                  ) : bookSearch.data?.items.length === 0 ? (
                    <p className="px-4 py-3 text-xs text-muted-foreground">
                      Không tìm thấy sách khớp với "{debounced.trim()}".
                    </p>
                  ) : (
                    <ul className="space-y-0.5">
                      {bookSearch.data?.items.map((book, index) => (
                        <li key={book.id}>
                          <button
                            type="button"
                            onMouseEnter={() => setHighlight(navCount + index)}
                            onClick={() => select(navCount + index)}
                            className={cn(
                              'flex w-full items-center gap-3 rounded-xl px-2.5 py-2 text-left transition-colors',
                              highlight === navCount + index ? 'bg-primary/10' : 'hover:bg-muted/60',
                            )}
                          >
                            <div className="h-9 w-7 shrink-0 overflow-hidden rounded border bg-muted">
                              <ImageWithFallback src={book.imageUrl} alt={book.title} className="h-full w-full object-cover" />
                            </div>
                            <div className="min-w-0 flex-1">
                              <p className="truncate text-sm font-medium">{book.title}</p>
                              <p className="truncate text-[11px] text-muted-foreground">
                                {book.author?.name ?? 'Tác giả'} · {formatCurrency(book.price)}
                              </p>
                            </div>
                            <TrendingUp className="h-3.5 w-3.5 shrink-0 text-muted-foreground/50" />
                          </button>
                        </li>
                      ))}
                    </ul>
                  )}
                </div>
              )}

              {navCount === 0 && !shouldSearch && (
                <p className="px-4 py-4 text-center text-xs text-muted-foreground">
                  Gõ ít nhất 2 ký tự để tìm kiếm sách.
                </p>
              )}
            </div>
          </div>
        </div>
      )}
    </>
  )
}