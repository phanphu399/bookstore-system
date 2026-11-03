import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { useInfiniteQuery, useQuery } from '@tanstack/react-query'
import {
  Check,
  ChevronRight,
  Filter,
  RotateCcw,
  SlidersHorizontal,
  X,
} from 'lucide-react'
import { booksApi } from '@/api/books.ts'
import { categoriesApi } from '@/api/catalog.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import {
  BOOK_LEVELS,
  BOOK_SORTS,
  type BookBrowseQuery,
  type BookLevel,
  type BookSort,
  type CategoryResponse,
} from '@/types/catalog.ts'
import { formatNumber } from '@/lib/format.ts'
import { useIsDesktop } from '@/lib/useMediaQuery.ts'

const LEVEL_LABELS: Record<BookLevel, string> = {
  BEGINNER: 'Cơ bản',
  INTERMEDIATE: 'Trung cấp',
  ADVANCED: 'Nâng cao',
  ALL_LEVELS: 'Mọi trình độ',
}
import { Button } from '@/features/shared/ui/Button.tsx'
import { CardGridSkeleton } from '@/features/shared/ui/Skeleton.tsx'
import { EmptyState } from '@/features/shared/ui/EmptyState.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { Pagination } from '@/features/shared/ui/Pagination.tsx'
import { Select } from '@/features/shared/ui/Select.tsx'
import { BookGrid } from '@/features/shared/components/BookGrid.tsx'
import { SearchSuggest } from '@/features/shared/components/SearchSuggest.tsx'
import { AiChatWidget } from '@/features/ai/components/AiChatWidget.tsx'
import { cn } from '@/lib/utils.ts'

const PAGE_SIZE = 12
const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i
const SORT_VALUES: BookSort[] = BOOK_SORTS.map((s) => s.value)
/** ALL_LEVELS là giá trị "mặc định", không gửi lên API (trước đây gửi nguyên → 0 kết quả). */
const LEVEL_OPTIONS = BOOK_LEVELS.filter((lvl) => lvl !== 'ALL_LEVELS')

/** Đọc giá từ URL: chỉ giữ số > 0, mọi giá trị hỏng (abc, -5, ...) → bỏ lọc thay vì 400. */
const parsePriceParam = (value: string): number | undefined => {
  if (!value) return undefined
  const n = Number(value)
  return Number.isFinite(n) && n > 0 ? Math.floor(n) : undefined
}

/** Chuẩn hoá input giá trước khi ghi ngược vào URL (undefined = xoá bộ lọc giá). */
const normalizePriceInput = (value: string): string | undefined => {
  const trimmed = value.trim()
  if (trimmed === '') return undefined
  const n = Number(trimmed)
  return Number.isFinite(n) && n > 0 ? String(Math.floor(n)) : undefined
}

/**
 * Trang danh mục & tìm kiếm sách (Chuyên nghiệp & Chuẩn Responsive):
 * - URL là NGUỒN DUY NHẤT của bộ lọc: đọc tới đâu sanitize tới đó → URL dán tay sai
 *   không làm 400/không lệch giữa URL và UI.
 * - Desktop: Sidebar bộ lọc chuyên sâu + toolbar sắp xếp linh hoạt
 * - Mobile: Bộ lọc Bottom Drawer trượt lên tiện lợi
 * - Phân trang có số trang + Active filter chips
 */
export function BookListPage() {
  const [params, setParams] = useSearchParams()
  const isDesktop = useIsDesktop('lg')
  const loadMoreRef = useRef<HTMLDivElement | null>(null)

  // ---- Đọc & sanitize tham số từ URL -------------------------------------
  const rawQ = (params.get('q') ?? '').trim()
  const categoryIdParam = params.get('categoryId') ?? ''
  const categoryId = UUID_RE.test(categoryIdParam) ? categoryIdParam : ''
  const rawLevel = (params.get('level') ?? '').trim().toUpperCase()
  const level = (LEVEL_OPTIONS as string[]).includes(rawLevel) ? (rawLevel as BookLevel) : ''
  const rawSort = params.get('sort')
  const sortParam = rawSort && (SORT_VALUES as string[]).includes(rawSort)
    ? (rawSort as BookSort)
    : null
  // Không sort trên URL: tìm kiếm → "Liên quan nhất", còn lại → "Mới nhất".
  const sort: BookSort = sortParam ?? (rawQ ? 'relevance' : 'newest')
  const available = params.get('available') === 'true'
  const rawPage = Number(params.get('page') ?? 1)
  const page = Number.isFinite(rawPage) && rawPage >= 1 ? Math.floor(rawPage) : 1
  const minPriceRaw = params.get('minPrice') ?? ''
  const maxPriceRaw = params.get('maxPrice') ?? ''
  const minPrice = parsePriceParam(minPriceRaw)
  const maxPrice = parsePriceParam(maxPriceRaw)
  const rawMinRating = Number(params.get('minRating') ?? '')
  const minRating = Number.isFinite(rawMinRating) && rawMinRating >= 1 && rawMinRating <= 5
    ? rawMinRating
    : undefined

  const [search, setSearch] = useState(rawQ)
  const [minInput, setMinInput] = useState(minPriceRaw)
  const [maxInput, setMaxInput] = useState(maxPriceRaw)
  const [mobileFilterOpen, setMobileFilterOpen] = useState(false)

  useEffect(() => {
    setSearch(rawQ)
  }, [rawQ])

  // URL → input (Back/Forward, pill, reset): input luôn phản ánh đúng bộ lọc đang thấy.
  useEffect(() => {
    setMinInput(minPriceRaw)
    setMaxInput(maxPriceRaw)
  }, [minPriceRaw, maxPriceRaw])

  const updateParams = useCallback(
    (updates: Record<string, string | undefined>, resetPage = true, replace = false) => {
      const next = new URLSearchParams(params)
      for (const [key, value] of Object.entries(updates)) {
        if (value === undefined || value === '') next.delete(key)
        else next.set(key, value)
      }
      if (resetPage) next.delete('page')
      setParams(next, { replace })
    },
    [params, setParams],
  )

  // Gõ giá → ghi vào URL sau 400ms (replace: không spam lịch sử Back).
  // URL luôn đồng bộ với input → không còn lệch "UI còn giá nhưng URL thì không".
  useEffect(() => {
    const timer = window.setTimeout(() => {
      const nextMin = normalizePriceInput(minInput)
      const nextMax = normalizePriceInput(maxInput)
      if (nextMin === minPriceRaw && nextMax === maxPriceRaw) return
      updateParams({ minPrice: nextMin, maxPrice: nextMax }, true, true)
    }, 400)
    return () => window.clearTimeout(timer)
  }, [minInput, maxInput, minPriceRaw, maxPriceRaw, updateParams])

  const categories = useQuery({
    queryKey: queryKeys.categories,
    queryFn: categoriesApi.list,
    staleTime: 5 * 60_000,
  })

  // Cây danh mục phẳng theo thứ tự cha → con (gốc trước, thụt lề theo depth).
  const categoryTree = useMemo(() => {
    const list = categories.data ?? []
    const childrenOf = new Map<string, CategoryResponse[]>()
    for (const item of list) {
      if (!item.parentId) continue
      const bucket = childrenOf.get(item.parentId)
      if (bucket) bucket.push(item)
      else childrenOf.set(item.parentId, [item])
    }
    const rows: { cat: CategoryResponse; depth: number }[] = []
    const visited = new Set<string>()
    const walk = (cat: CategoryResponse, depth: number) => {
      if (visited.has(cat.id)) return
      visited.add(cat.id)
      rows.push({ cat, depth })
      for (const child of childrenOf.get(cat.id) ?? []) walk(child, depth + 1)
    }
    for (const item of list) if (!item.parentId) walk(item, 0)
    for (const item of list) walk(item, 0) // danh mục mồ côi (cha không có trong danh sách)
    return rows
  }, [categories.data])

  const rootCategories = useMemo(
    () => (categories.data ?? []).filter((item) => !item.parentId),
    [categories.data],
  )

  const query: BookBrowseQuery = {
    q: rawQ || undefined,
    categoryId: categoryId || undefined,
    level: level || undefined,
    sort,
    available: available || undefined,
    minPrice,
    maxPrice,
    minRating,
    page,
    size: PAGE_SIZE,
  }

  const books = useQuery({
    queryKey: queryKeys.books(query),
    queryFn: () => booksApi.browse(query),
    enabled: isDesktop,
  })

  // Mobile: "load more" — gom nhiều trang vào một danh sách thay cho phân trang.
  const mobileFilters: BookBrowseQuery = {
    q: rawQ || undefined,
    categoryId: categoryId || undefined,
    level: level || undefined,
    sort,
    available: available || undefined,
    minPrice,
    maxPrice,
    minRating,
    size: PAGE_SIZE,
  }

  const mobileBooks = useInfiniteQuery({
    queryKey: ['books', 'mobile', mobileFilters] as const,
    queryFn: ({ pageParam }) => booksApi.browse({ ...mobileFilters, page: pageParam as number, size: PAGE_SIZE }),
    initialPageParam: page,
    getNextPageParam: (lastPage) => (lastPage.page < lastPage.totalPages ? lastPage.page + 1 : undefined),
    enabled: !isDesktop,
  })

  // URL trang vượt quá tổng số trang (hết sách giữa chừng) → backend đã kẹp về trang
  // hợp lệ; đồng bộ lại URL cho khớp để phân trang/Back không trỏ vào trang không tồn tại.
  useEffect(() => {
    if (!isDesktop || !books.data || books.data.page === page) return
    updateParams({ page: books.data.page > 1 ? String(books.data.page) : undefined }, false, true)
  }, [isDesktop, books.data, page, updateParams])

  const mobileItems = mobileBooks.data?.pages.flatMap((page) => page.items) ?? []

  const hasMoreMobile = mobileBooks.hasNextPage
  const fetchingMoreMobile = mobileBooks.isFetchingNextPage
  const fetchMoreMobile = mobileBooks.fetchNextPage

  // Auto-load thêm khi cuộn chạm cuối danh sách (mobile + tablet).
  useEffect(() => {
    const sentinel = loadMoreRef.current
    if (!sentinel || !hasMoreMobile || fetchingMoreMobile) return
    const observer = new IntersectionObserver(
      (entries) => {
        if (entries.some((entry) => entry.isIntersecting)) void fetchMoreMobile()
      },
      { rootMargin: '240px' },
    )
    observer.observe(sentinel)
    return () => observer.disconnect()
  }, [hasMoreMobile, fetchingMoreMobile, fetchMoreMobile])

  const loadMore = useCallback(() => {
    if (hasMoreMobile && !fetchingMoreMobile) {
      void fetchMoreMobile()
    }
  }, [hasMoreMobile, fetchingMoreMobile, fetchMoreMobile])

  // Đặt lại: xoá toàn bộ bộ lọc, GIỮ cách sắp xếp đang chọn (không đổi thứ tự hiển thị).
  const resetAllFilters = () => {
    setSearch('')
    setMinInput('')
    setMaxInput('')
    const next = new URLSearchParams()
    if (sortParam) next.set('sort', sortParam)
    setParams(next)
    setMobileFilterOpen(false)
  }

  const clearPriceFilter = () => {
    setMinInput('')
    setMaxInput('')
    updateParams({ minPrice: undefined, maxPrice: undefined })
  }

  const activeCategory = categories.data?.find((item) => item.id === categoryId)

  // Đếm số lượng bộ lọc đang áp dụng
  const activeFiltersCount = [
    Boolean(rawQ),
    Boolean(categoryId),
    Boolean(level),
    Boolean(minPrice || maxPrice),
    Boolean(minRating),
    available,
  ].filter(Boolean).length

  // Nhãn chip khoảng giá (đảo From/To nếu người dùng nhập ngược).
  const priceChipLabel = (() => {
    if (minPrice !== undefined && maxPrice !== undefined) {
      const [from, to] = minPrice > maxPrice ? [maxPrice, minPrice] : [minPrice, maxPrice]
      return `Giá: ${formatNumber(from)}–${formatNumber(to)}đ`
    }
    if (minPrice !== undefined) return `Từ ${formatNumber(minPrice)}đ`
    if (maxPrice !== undefined) return `Đến ${formatNumber(maxPrice)}đ`
    return null
  })()

  const pillClass = (active: boolean) =>
    cn(
      'shrink-0 rounded-full px-3 py-1 text-xs font-medium transition-all cursor-pointer',
      active
        ? 'bg-primary text-primary-foreground font-semibold shadow-2xs'
        : 'border border-border/80 bg-background text-muted-foreground hover:bg-muted hover:text-foreground',
    )

  return (
    <div className="space-y-6">
      {/* 0. Breadcrumbs Navigation */}
      <nav className="flex items-center gap-1.5 text-xs text-muted-foreground">
        <Link to="/" className="hover:text-primary transition-colors">
          Trang chủ
        </Link>
        <ChevronRight className="h-3.5 w-3.5" />
        <span className="font-medium text-foreground">Kho sách</span>
        {activeCategory && (
          <>
            <ChevronRight className="h-3.5 w-3.5" />
            <span className="truncate max-w-[200px] font-medium text-foreground">
              {activeCategory.name}
            </span>
          </>
        )}
        {rawQ && (
          <>
            <ChevronRight className="h-3.5 w-3.5" />
            <span className="truncate max-w-[160px] font-medium text-foreground">
              “{rawQ}”
            </span>
          </>
        )}
      </nav>

      {/* 1. Header Trang & Thống Kê */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 border-b pb-4">
        <div>
          <h1 className="text-2xl sm:text-3xl font-bold tracking-tight text-foreground">
            {activeCategory ? activeCategory.name : 'Kho Sách Toàn Diện'}
          </h1>
          <p className="text-xs sm:text-sm text-muted-foreground mt-1">
            {books.data ? (
              `Tìm thấy ${formatNumber(books.data.totalElements)} cuốn sách phù hợp`
            ) : mobileBooks.data ? (
              `Tìm thấy ${formatNumber(mobileBooks.data.pages[0]?.totalElements ?? 0)} cuốn sách phù hợp`
            ) : (
              'Đang tải danh sách sách…'
            )}
            {rawQ && (
              <span>
                {' '}cho từ khoá <span className="font-semibold text-foreground">“{rawQ}”</span>
              </span>
            )}
          </p>
        </div>

        {/* Mobile Filter & Sort Triggers */}
        <div className="flex items-center gap-2 lg:hidden">
          <Button
            variant="outline"
            size="sm"
            onClick={() => setMobileFilterOpen(true)}
            className="min-w-0 flex-1 sm:flex-none justify-center rounded-lg"
          >
            <SlidersHorizontal className="h-4 w-4 mr-1.5 shrink-0" />
            <span className="truncate">Bộ lọc {activeFiltersCount > 0 && `(${activeFiltersCount})`}</span>
          </Button>

          <Select
            value={sort}
            onChange={(e) => updateParams({ sort: e.target.value }, true, true)}
            className="w-full max-w-[9.5rem] text-xs h-9 sm:w-44"
          >
            {BOOK_SORTS.map((s) => (
              <option key={s.value} value={s.value}>
                {s.label}
              </option>
            ))}
          </Select>
        </div>
      </div>

      {/* 1.1. Quick Filter Pills Bar (Horizontal Scroll on Mobile & Desktop) */}
      <div className="flex items-center gap-1.5 overflow-x-auto scrollbar-none pb-1 -mt-2">
        <button type="button" onClick={resetAllFilters} className={pillClass(activeFiltersCount === 0)}>
          Tất cả
        </button>

        <button
          type="button"
          onClick={() => updateParams({ sort: sort === 'rating_desc' ? undefined : 'rating_desc' })}
          className={pillClass(sort === 'rating_desc')}
        >
          Đánh giá cao
        </button>

        <button
          type="button"
          onClick={() => updateParams({ sort: sort === 'newest' ? undefined : 'newest' })}
          className={pillClass(sort === 'newest')}
        >
          Mới nhất
        </button>

        <button
          type="button"
          onClick={() => updateParams({ sort: sort === 'price_asc' ? undefined : 'price_asc' })}
          className={pillClass(sort === 'price_asc')}
        >
          Giá tăng dần
        </button>

        <button
          type="button"
          onClick={() =>
            updateParams({ maxPrice: maxPrice === 150000 ? undefined : '150000', minPrice: undefined })
          }
          className={pillClass(maxPrice === 150000)}
        >
          &le; 150.000đ
        </button>

        <button
          type="button"
          onClick={() => updateParams({ available: available ? undefined : 'true' })}
          className={pillClass(available)}
        >
          Chỉ còn hàng
        </button>

        {/* Quick Category shortcuts — danh mục GỐC (không lẫn danh mục con alphabetical) */}
        {rootCategories.slice(0, 4).map((cat) => (
          <button
            key={cat.id}
            type="button"
            onClick={() => updateParams({ categoryId: categoryId === cat.id ? undefined : cat.id })}
            className={pillClass(categoryId === cat.id)}
          >
            {cat.name}
          </button>
        ))}
      </div>

      {/* 2. Main Content: 2 Columns Layout on Desktop */}
      <div className="grid grid-cols-1 lg:grid-cols-[260px_1fr] gap-8 items-start">
        {/* Desktop Sidebar Filters */}
        <aside className="hidden lg:block space-y-6 sticky top-24 rounded-2xl border bg-card p-5 shadow-xs">
          <div className="flex items-center justify-between border-b pb-3">
            <h2 className="text-sm font-bold tracking-wider uppercase flex items-center gap-2 text-foreground">
              <Filter className="h-4 w-4 text-primary" /> Bộ lọc tìm kiếm
            </h2>
            {activeFiltersCount > 0 && (
              <button
                onClick={resetAllFilters}
                className="text-xs text-muted-foreground hover:text-destructive flex items-center gap-1 transition-colors"
              >
                <RotateCcw className="h-3 w-3" /> Đặt lại
              </button>
            )}
          </div>

          {/* Keyword search in sidebar — cùng cơ chế gợi ý với trang chủ (search-as-you-type).
              key={rawQ} remount kèm defaultValue để ô luôn hiển thị từ khoá hiện tại. */}
          <div className="space-y-1.5">
            <label className="text-xs font-semibold text-foreground">Từ khoá</label>
            <SearchSuggest
              key={rawQ}
              defaultValue={rawQ}
              onSubmit={(term) => updateParams({ q: term })}
              placeholder="Tìm kiếm sách…"
              className="rounded-lg"
            />
          </div>

          {/* Categories filter list — cây danh mục (cha → con thụt lề) */}
          <div className="space-y-2">
            <label className="text-xs font-semibold text-foreground">Danh mục</label>
            <div className="max-h-52 overflow-y-auto space-y-1 pr-1 text-xs">
              <button
                type="button"
                onClick={() => updateParams({ categoryId: undefined })}
                className={cn(
                  'w-full text-left px-2.5 py-1.5 rounded-lg transition-colors flex items-center justify-between',
                  !categoryId ? 'bg-primary/10 text-primary font-semibold' : 'text-muted-foreground hover:bg-muted',
                )}
              >
                <span>Tất cả danh mục</span>
                {!categoryId && <Check className="h-3 w-3" />}
              </button>
              {categoryTree.map(({ cat, depth }) => (
                <button
                  key={cat.id}
                  type="button"
                  style={{ paddingLeft: `${0.625 + depth * 0.875}rem` }}
                  onClick={() => updateParams({ categoryId: cat.id })}
                  className={cn(
                    'w-full text-left py-1.5 pr-2.5 rounded-lg transition-colors flex items-center justify-between',
                    categoryId === cat.id
                      ? 'bg-primary/10 text-primary font-semibold'
                      : 'text-muted-foreground hover:bg-muted',
                  )}
                >
                  <span className="truncate">
                    {depth > 0 && <span className="text-muted-foreground/60">└ </span>}
                    {cat.name}
                  </span>
                  {categoryId === cat.id && <Check className="h-3 w-3 shrink-0" />}
                </button>
              ))}
            </div>
          </div>

          {/* Level filter */}
          <div className="space-y-2 border-t pt-4">
            <label className="text-xs font-semibold text-foreground">Trình độ</label>
            <div className="space-y-1 text-xs">
              <button
                type="button"
                onClick={() => updateParams({ level: undefined })}
                className={cn(
                  'w-full text-left px-2.5 py-1.5 rounded-lg transition-colors',
                  !level ? 'bg-primary/10 text-primary font-semibold' : 'text-muted-foreground hover:bg-muted',
                )}
              >
                Tất cả trình độ
              </button>
              {LEVEL_OPTIONS.map((lvl) => (
                <button
                  key={lvl}
                  type="button"
                  onClick={() => updateParams({ level: lvl })}
                  className={cn(
                    'w-full text-left px-2.5 py-1.5 rounded-lg transition-colors flex items-center justify-between',
                    level === lvl
                      ? 'bg-primary/10 text-primary font-semibold'
                      : 'text-muted-foreground hover:bg-muted',
                  )}
                >
                  <span>{LEVEL_LABELS[lvl]}</span>
                  {level === lvl && <Check className="h-3 w-3" />}
                </button>
              ))}
            </div>
          </div>

          {/* Price Range Filter */}
          <div className="space-y-2 border-t pt-4">
            <label className="text-xs font-semibold text-foreground">Khoảng giá (VND)</label>
            <div className="grid grid-cols-2 gap-2">
              <Input
                type="number"
                placeholder="Từ"
                value={minInput}
                onChange={(e) => setMinInput(e.target.value)}
                className="h-8 text-xs"
              />
              <Input
                type="number"
                placeholder="Đến"
                value={maxInput}
                onChange={(e) => setMaxInput(e.target.value)}
                className="h-8 text-xs"
              />
            </div>
            <Button
              variant="outline"
              size="sm"
              onClick={() =>
                updateParams({
                  minPrice: normalizePriceInput(minInput),
                  maxPrice: normalizePriceInput(maxInput),
                })
              }
              className="w-full text-xs h-8 mt-1"
            >
              Áp dụng giá
            </Button>
          </div>

          {/* Rating filter */}
          <div className="space-y-2 border-t pt-4">
            <label className="text-xs font-semibold text-foreground">Đánh giá tối thiểu</label>
            <div className="flex flex-wrap gap-1.5">
              {[5, 4, 3, 2, 1].map((stars) => (
                <button
                  key={stars}
                  type="button"
                  onClick={() => updateParams({ minRating: minRating === stars ? undefined : String(stars) })}
                  className={pillClass(minRating === stars)}
                  title={`${stars} sao trở lên`}
                >
                  <span className="text-amber-500">{'★'.repeat(stars)}</span>
                </button>
              ))}
            </div>
          </div>

          {/* In stock checkbox */}
          <div className="border-t pt-4">
            <label className="flex items-center gap-2 cursor-pointer text-xs font-medium text-foreground">
              <input
                type="checkbox"
                checked={available}
                onChange={(e) => updateParams({ available: e.target.checked ? 'true' : undefined })}
                className="rounded border-input h-4 w-4 text-primary focus:ring-primary"
              />
              <span>Chỉ hiện sách còn hàng</span>
            </label>
          </div>
        </aside>

        {/* Right Area: Toolbar + Grid + Pagination */}
        <div className="space-y-6">
          {/* Desktop Toolbar (Sorting & Active Chips) */}
          <div className="hidden lg:flex items-center justify-between gap-4 rounded-xl border bg-card px-4 py-2.5 shadow-2xs">
            {/* Active filter chips */}
            <div className="flex flex-wrap items-center gap-1.5 flex-1">
              <span className="text-xs text-muted-foreground font-medium mr-1">Bộ lọc:</span>
              {rawQ && (
                <span className="inline-flex items-center gap-1 rounded-md bg-muted px-2 py-1 text-xs text-foreground font-medium">
                  Từ khoá: {rawQ}
                  <button onClick={() => updateParams({ q: undefined })} className="hover:text-destructive">
                    <X className="h-3 w-3" />
                  </button>
                </span>
              )}
              {activeCategory && (
                <span className="inline-flex items-center gap-1 rounded-md bg-muted px-2 py-1 text-xs text-foreground font-medium">
                  {activeCategory.name}
                  <button onClick={() => updateParams({ categoryId: undefined })} className="hover:text-destructive">
                    <X className="h-3 w-3" />
                  </button>
                </span>
              )}
              {level && (
                <span className="inline-flex items-center gap-1 rounded-md bg-muted px-2 py-1 text-xs text-foreground font-medium">
                  Trình độ: {LEVEL_LABELS[level] ?? level}
                  <button onClick={() => updateParams({ level: undefined })} className="hover:text-destructive">
                    <X className="h-3 w-3" />
                  </button>
                </span>
              )}
              {priceChipLabel && (
                <span className="inline-flex items-center gap-1 rounded-md bg-muted px-2 py-1 text-xs text-foreground font-medium">
                  {priceChipLabel}
                  <button onClick={clearPriceFilter} className="hover:text-destructive">
                    <X className="h-3 w-3" />
                  </button>
                </span>
              )}
              {minRating !== undefined && (
                <span className="inline-flex items-center gap-1 rounded-md bg-muted px-2 py-1 text-xs text-foreground font-medium">
                  <span className="text-amber-500">{'★'.repeat(minRating)}</span> trở lên
                  <button onClick={() => updateParams({ minRating: undefined })} className="hover:text-destructive">
                    <X className="h-3 w-3" />
                  </button>
                </span>
              )}
              {available && (
                <span className="inline-flex items-center gap-1 rounded-md bg-muted px-2 py-1 text-xs text-foreground font-medium">
                  Còn hàng
                  <button onClick={() => updateParams({ available: undefined })} className="hover:text-destructive">
                    <X className="h-3 w-3" />
                  </button>
                </span>
              )}
              {activeFiltersCount === 0 && (
                <span className="text-xs text-muted-foreground">Mặc định</span>
              )}
            </div>

            {/* Sort Select */}
            <div className="flex items-center gap-2">
              <span className="text-xs text-muted-foreground font-medium shrink-0">Sắp xếp:</span>
              <Select
                value={sort}
                onChange={(e) => updateParams({ sort: e.target.value }, true, true)}
                className="w-48 text-xs h-8"
              >
                {BOOK_SORTS.map((s) => (
                  <option key={s.value} value={s.value}>
                    {s.label}
                  </option>
                ))}
              </Select>
            </div>
          </div>

          {/* Books Result Grid */}
          {isDesktop ? (
            books.isLoading ? (
              <CardGridSkeleton count={12} className="grid-cols-2 md:grid-cols-3 lg:grid-cols-3 xl:grid-cols-4 gap-3.5 sm:gap-4 lg:gap-5" />
            ) : books.isError ? (
              <ErrorState error={books.error} onRetry={() => books.refetch()} />
            ) : (books.data?.items?.length ?? 0) === 0 ? (
              <EmptyState
                title="Không tìm thấy cuốn sách nào"
                description="Hãy thử thay đổi từ khoá tìm kiếm hoặc mở rộng khoảng giá và bộ lọc của bạn."
                action={
                  <Button variant="outline" onClick={resetAllFilters}>
                    Xoá tất cả bộ lọc
                  </Button>
                }
              />
            ) : (
              <div className="space-y-8">
                <BookGrid
                  books={books.data?.items ?? []}
                  className="grid-cols-2 md:grid-cols-3 lg:grid-cols-3 xl:grid-cols-4 gap-3.5 sm:gap-4 lg:gap-5"
                />

                {/* Phân trang đầy đủ số trang */}
                {books.data && books.data.totalPages > 1 && (
                  <div className="border-t pt-6">
                    <Pagination
                      page={books.data.page}
                      totalPages={books.data.totalPages}
                      totalElements={books.data.totalElements}
                      onPageChange={(nextPage) => updateParams({ page: String(nextPage) }, false)}
                    />
                  </div>
                )}
              </div>
            )
          ) : mobileBooks.isLoading ? (
            <CardGridSkeleton count={6} className="grid-cols-2 sm:grid-cols-3 gap-3.5 sm:gap-4" />
          ) : mobileBooks.isError ? (
            <ErrorState error={mobileBooks.error} onRetry={() => mobileBooks.refetch()} />
          ) : mobileItems.length === 0 ? (
            <EmptyState
              title="Không tìm thấy cuốn sách nào"
              description="Hãy thử thay đổi từ khoá tìm kiếm hoặc mở rộng khoảng giá và bộ lọc của bạn."
              action={
                <Button variant="outline" onClick={resetAllFilters}>
                  Xoá tất cả bộ lọc
                </Button>
              }
            />
          ) : (
            <div className="space-y-6">
              <BookGrid
                books={mobileItems}
                className="grid-cols-2 sm:grid-cols-3 gap-3.5 sm:gap-4"
              />

              {/* Load-more / infinite scroll trên mobile (thay cho phân trang) */}
              {hasMoreMobile && (
                <div ref={loadMoreRef} className="flex justify-center pt-2">
                  <Button
                    variant="outline"
                    onClick={loadMore}
                    loading={fetchingMoreMobile}
                    className="h-9 rounded-lg px-6 text-xs font-semibold"
                  >
                    {fetchingMoreMobile ? 'Đang tải thêm…' : 'Tải thêm sách'}
                  </Button>
                </div>
              )}
            </div>
          )}
        </div>
      </div>

      {/* Bong bóng chat AI nổi — mở nhanh trợ lý tư vấn ngay khi duyệt sách */}
      <AiChatWidget />

      {/* 3. Mobile Filter Modal / Bottom Sheet */}
      {mobileFilterOpen && (
        <div className="fixed inset-0 z-50 lg:hidden">
          <div className="fixed inset-0 bg-black/50 backdrop-blur-xs" onClick={() => setMobileFilterOpen(false)} />
          <div className="fixed inset-y-0 right-0 w-full max-w-sm bg-background p-6 shadow-2xl flex flex-col justify-between animate-in slide-in-from-right">
            <div className="space-y-6 overflow-y-auto">
              <div className="flex items-center justify-between border-b pb-4">
                <h3 className="font-bold text-base flex items-center gap-2">
                  <SlidersHorizontal className="h-4 w-4 text-primary" /> Bộ lọc sách
                </h3>
                <Button variant="ghost" size="icon" onClick={() => setMobileFilterOpen(false)}>
                  <X className="h-4 w-4" />
                </Button>
              </div>

              {/* Search */}
              <div className="space-y-2">
                <label className="text-xs font-semibold">Từ khoá</label>
                <Input
                  value={search}
                  onChange={(e) => setSearch(e.target.value)}
                  placeholder="Nhập tên sách..."
                  className="h-9 text-xs"
                />
              </div>

              {/* Categories */}
              <div className="space-y-2">
                <label className="text-xs font-semibold">Danh mục</label>
                <select
                  value={categoryId}
                  onChange={(e) => updateParams({ categoryId: e.target.value || undefined })}
                  className="w-full h-9 rounded-md border text-xs px-2 bg-background"
                >
                  <option value="">Tất cả danh mục</option>
                  {categoryTree.map(({ cat, depth }) => (
                    <option key={cat.id} value={cat.id}>
                      {depth > 0 ? `${'\u00A0'.repeat(depth * 2)}└ ${cat.name}` : cat.name}
                    </option>
                  ))}
                </select>
              </div>

              {/* Level */}
              <div className="space-y-2">
                <label className="text-xs font-semibold">Trình độ</label>
                <select
                  value={level}
                  onChange={(e) => updateParams({ level: e.target.value || undefined })}
                  className="w-full h-9 rounded-md border text-xs px-2 bg-background"
                >
                  <option value="">Tất cả trình độ</option>
                  {LEVEL_OPTIONS.map((lvl) => (
                    <option key={lvl} value={lvl}>
                      {LEVEL_LABELS[lvl]}
                    </option>
                  ))}
                </select>
              </div>

              {/* Price */}
              <div className="space-y-2">
                <label className="text-xs font-semibold">Khoảng giá</label>
                <div className="grid grid-cols-2 gap-2">
                  <Input
                    type="number"
                    placeholder="Từ"
                    value={minInput}
                    onChange={(e) => setMinInput(e.target.value)}
                    className="h-9 text-xs"
                  />
                  <Input
                    type="number"
                    placeholder="Đến"
                    value={maxInput}
                    onChange={(e) => setMaxInput(e.target.value)}
                    className="h-9 text-xs"
                  />
                </div>
              </div>

              {/* Rating */}
              <div className="space-y-2">
                <label className="text-xs font-semibold">Đánh giá tối thiểu</label>
                <div className="flex flex-wrap gap-1.5">
                  {[5, 4, 3, 2, 1].map((stars) => (
                    <button
                      key={stars}
                      type="button"
                      onClick={() => updateParams({ minRating: minRating === stars ? undefined : String(stars) })}
                      className={pillClass(minRating === stars)}
                      title={`${stars} sao trở lên`}
                    >
                      <span className="text-amber-500">{'★'.repeat(stars)}</span>
                    </button>
                  ))}
                </div>
              </div>

              {/* Available */}
              <label className="flex items-center gap-2 cursor-pointer text-xs font-medium pt-2">
                <input
                  type="checkbox"
                  checked={available}
                  onChange={(e) => updateParams({ available: e.target.checked ? 'true' : undefined })}
                  className="rounded h-4 w-4 text-primary"
                />
                <span>Chỉ hiện sách còn hàng</span>
              </label>
            </div>

            <div className="border-t pt-4 flex gap-2">
              <Button variant="outline" className="flex-1" onClick={resetAllFilters}>
                Đặt lại
              </Button>
              <Button
                className="flex-1"
                onClick={() => {
                  updateParams({
                    q: search,
                    minPrice: normalizePriceInput(minInput),
                    maxPrice: normalizePriceInput(maxInput),
                  })
                  setMobileFilterOpen(false)
                }}
              >
                Áp dụng
              </Button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
