import { useState, type ReactNode } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  BookOpen,
  Pencil,
  Plus,
  RefreshCw,
  RotateCcw,
  Search,
  Sparkles,
  Trash2,
  Upload,
  X,
} from 'lucide-react'
import { adminApi } from '@/api/admin.ts'
import type { AdminBookListItem, AdminBookListQuery } from '@/api/admin.ts'
import { booksApi } from '@/api/books.ts'
import { categoriesApi } from '@/api/catalog.ts'
import { errorMessage } from '@/api/client.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { formatCurrency, formatNumber } from '@/lib/format.ts'
import type { BookLevel, ImportColumnSpec } from '@/types/catalog.ts'
import { useDebounce } from '@/app/hooks/useDebounce.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { AdminButton } from '@/features/admin/ui/AdminButton.tsx'
import { BookFormDialog } from '@/features/admin/components/BookFormDialog.tsx'
import { BulkImportDialog } from '@/features/admin/components/BulkImportDialog.tsx'
import { ConfirmDialog } from '@/features/shared/ui/ConfirmDialog.tsx'
import { Dialog } from '@/features/shared/ui/Dialog.tsx'
import { EmptyState } from '@/features/shared/ui/EmptyState.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { ExportCsvButton } from '@/features/shared/ui/ExportCsvButton.tsx'
import { ImageWithFallback } from '@/features/shared/ui/ImageWithFallback.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { PageHeader } from '@/features/shared/ui/PageHeader.tsx'
import { Pagination } from '@/features/shared/ui/Pagination.tsx'
import { Select } from '@/features/shared/ui/Select.tsx'
import { TableSkeleton } from '@/features/shared/ui/Skeleton.tsx'
import { StatusBadge } from '@/features/shared/ui/StatusBadge.tsx'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/features/shared/ui/Table.tsx'
import { cn } from '@/lib/utils.ts'

const PAGE_SIZE = 10

type StockFilter = 'ALL' | 'IN_STOCK' | 'LOW_STOCK' | 'OUT_OF_STOCK'

/**
 * Một ô lọc có nhãn: nhãn nằm trên control nên các combobox xếp ngang vẫn thẳng
 * hàng, và không phải đoán nghĩa chỉ từ giá trị đang chọn ("Tất cả tồn kho",
 * "Tất cả độ khó"…).
 */
function FilterField({
  label,
  htmlFor,
  className,
  children,
}: {
  label: string
  htmlFor: string
  className?: string
  children: ReactNode
}) {
  return (
    <div className={cn('min-w-0', className)}>
      <label
        htmlFor={htmlFor}
        className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-muted-foreground"
      >
        {label}
      </label>
      {children}
    </div>
  )
}

/**
 * Cột của file mẫu — phải khớp đúng `BookImporter.columns()`.
 *
 * <p>Backend so khớp tiêu đề theo cả `key` lẫn `label`, nên ghi sai nhãn ở đây
 * sẽ khiến file mẫu tải về thiếu cột bắt buộc và bị từ chối toàn bộ.
 */
const IMPORT_COLUMNS: ImportColumnSpec[] = [
  { key: 'title', label: 'Tiêu đề', required: true, sample: 'Tắt đèn người ta về' },
  { key: 'authorName', label: 'Tác giả', required: true, sample: 'Nguyễn Du' },
  { key: 'publisherName', label: 'NXB', required: true, sample: 'NXB Văn học' },
  { key: 'categoryName', label: 'Danh mục', required: true, sample: 'Văn học Việt Nam' },
  // ISBN để trống trong file mẫu: bản mẫu đi kèm mọi dòng trùng một ISBN thì chỉ dòng đầu
  // nhập được, các dòng sau bị backend bỏ qua im lặng vì trùng.
  { key: 'isbn', label: 'ISBN', required: false },
  { key: 'price', label: 'Giá (VND)', required: true, sample: '65000' },
  { key: 'quantity', label: 'Tồn kho', required: true, sample: '120' },
  { key: 'publicationYear', label: 'Năm xuất bản', required: false, sample: '2024' },
  { key: 'description', label: 'Mô tả', required: false, sample: 'Tiểu thuyết dài 250 trang' },
  { key: 'imageUrl', label: 'Ảnh', required: false, sample: 'https://example.com/cover.jpg' },
  { key: 'topics', label: 'Chủ đề', required: false, sample: 'Văn học;Tiểu thuyết' },
  { key: 'level', label: 'Độ khó', required: false, sample: 'Cơ bản' },
  { key: 'ageRange', label: 'Lứa tuổi', required: false, sample: '16+' },
  { key: 'active', label: 'Hiển thị', required: false, sample: 'Có' },
]

/**
 * Quản trị sách (Admin) — Chuẩn SaaS Catalog 2026:
 * - Hiển thị thumbnail bìa 3:4 sắc nét trong danh sách.
 * - Bộ lọc đa tiêu chí: Danh mục sách, Tình trạng kho, Phân cấp độ khó.
 * - Hỗ trợ nhập kho nhanh (Quick Restock Dialog) trực tiếp tại danh sách không cần mở form lớn.
 * - Đồng bộ vector Qdrant đơn lẻ và hàng loạt (Bulk Reindex).
 */
export function BooksAdminPage() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const [searchParams, setSearchParams] = useSearchParams()

  const [page, setPage] = useState(() => Number(searchParams.get('page')) || 1)
  const [search, setSearch] = useState('')
  const [selectedCategory, setSelectedCategory] = useState<string>('')
  const [selectedLevel, setSelectedLevel] = useState<BookLevel | ''>('')
  const [stockFilter, setStockFilter] = useState<StockFilter>('ALL')
  const [visibilityFilter, setVisibilityFilter] = useState<'all' | 'active' | 'inactive'>('all')
  const [sort, setSort] = useState<AdminBookListQuery['sort']>('newest')

  const [pendingDelete, setPendingDelete] = useState<string | null>(null)
  const [selectedIds, setSelectedIds] = useState<string[]>([])
  const [pendingBulkDelete, setPendingBulkDelete] = useState(false)
  const [restockBook, setRestockBook] = useState<AdminBookListItem | null>(null)
  const [restockQty, setRestockQty] = useState<number>(10)
  const [restockLoading, setRestockLoading] = useState(false)
  const [confirmReindexAllOpen, setConfirmReindexAllOpen] = useState(false)
  const [confirmReindexAllOpen2, setConfirmReindexAllOpen2] = useState(false)
  const [importOpen, setImportOpen] = useState(false)

  const debouncedSearch = useDebounce(search, 350)

  // Danh sách danh mục để lọc
  const categories = useQuery({
    queryKey: queryKeys.categories,
    queryFn: categoriesApi.list,
  })

  // Biểu mẫu thêm/sửa sách là popup đè lên danh sách, trạng thái nằm trong URL
  // (`?compose=new` / `?compose=<id>`) nên đóng popup không mất bộ lọc, tìm kiếm,
  // phân trang và nút quay lại của trình duyệt hoạt động đúng.
  const compose = searchParams.get('compose')
  const openCompose = (value: 'new' | string) => {
    const nextParams = new URLSearchParams(searchParams)
    nextParams.set('compose', value)
    setSearchParams(nextParams, { replace: false })
  }
  const closeCompose = () => {
    const nextParams = new URLSearchParams(searchParams)
    nextParams.delete('compose')
    setSearchParams(nextParams, { replace: false })
  }

  // Đồng bộ URL params
  const handlePageChange = (newPage: number) => {
    setPage(newPage)
    setSelectedIds([])
    const nextParams: Record<string, string> = { page: String(newPage) }
    if (selectedCategory) nextParams.category = selectedCategory
    setSearchParams(nextParams)
  }

  // Dùng endpoint admin (GET /api/admin/books) chứ không phải browse công khai: browse chỉ trả
  // sách active nên admin không thấy sách đang ẩn, và không có doanh thu/lượt bán thật.
  // Lọc tồn kho + sắp xếp theo doanh thu/lượt bán đã xử lý ở server nên phân trang luôn chính xác
  // (trước đây lọc LOW_STOCK phía client nên mỗi trang chỉ còn vài dòng).
  const params: AdminBookListQuery = {
    q: debouncedSearch.trim() || undefined,
    categoryId: selectedCategory || undefined,
    level: selectedLevel || undefined,
    stock:
      stockFilter === 'IN_STOCK'
        ? 'in'
        : stockFilter === 'OUT_OF_STOCK'
          ? 'out'
          : stockFilter === 'LOW_STOCK'
            ? 'low'
            : 'all',
    status: visibilityFilter,
    sort,
    page,
    size: PAGE_SIZE,
  }

  const books = useQuery({
    queryKey: ['admin', 'books', params],
    queryFn: () => adminApi.books(params),
  })

  // Tổng kho từ API: số sách hết hàng / sắp hết và giá trị tồn kho.
  const stockSummary = useQuery({
    queryKey: ['admin', 'books', 'stock-summary'],
    queryFn: () => adminApi.bookStockSummary(),
  })

  // React Query so khớp query key theo TIỀN TỐ, nên `['books']` không bao giờ chạm tới
  // `['admin','books',params]`. Phải invalidate theo đúng prefix, đồng thời báo lại cho
  // storefront vì restock/soft-delete cũng làm đổi `quantity`/`inStock`/`soldCount` ở đó.
  const invalidate = () => {
    void queryClient.invalidateQueries({ queryKey: ['admin', 'books'] })
    void queryClient.invalidateQueries({ queryKey: ['books'] })
  }

  /**
   * Nhập sách có thể tự tạo tác giả/NXB/danh mục đi kèm, nên làm mới cả ba danh
   * mục liên quan chứ không chỉ bảng sách.
   */
  const invalidateAfterImport = () => {
    invalidate()
    void queryClient.invalidateQueries({ queryKey: queryKeys.categories })
    void queryClient.invalidateQueries({ queryKey: ['authors'] })
    void queryClient.invalidateQueries({ queryKey: ['publishers'] })
    // Sách vừa nhập đều chưa có vector, nên phải đếm lại để nút re-index gợi ý
    // đúng số sách mới thay vì mặc định "re-index tất cả".
    void queryClient.invalidateQueries({ queryKey: ['admin', 'books', 'reindex-pending'] })
  }

  // Xoá sách
  const remove = useMutation({
    mutationFn: (id: string) => booksApi.remove(id),
    onSuccess: () => {
      toast.success('Đã xoá sách khỏi danh mục mở bán')
      setPendingDelete(null)
      setSelectedIds([])
      invalidate()
    },
    onError: (error) => {
      setPendingDelete(null)
      toast.error('Không thể xoá sách', errorMessage(error))
    },
  })

  // Reindex vector
  const reindex = useMutation({
    mutationFn: (id: string) => booksApi.reindex(id),
    onSuccess: () => {
      toast.success('Đã gửi yêu cầu reindex vector AI')
      invalidate()
    },
    onError: (error) => toast.error('Reindex thất bại', errorMessage(error)),
  })

  // Trạng thái re-index nhanh toàn bộ kho sách
  const reindexStatus = useQuery({
    queryKey: ['admin', 'books', 'reindex-status'],
    queryFn: () => booksApi.getReindexStatus(),
    refetchInterval: (query) => (query.state.data?.running ? 1500 : false),
  })

  /**
   * Số sách chưa có vector. Không gộp vào reindex-status vì endpoint đó bị poll mỗi
   * 1,5 giây suốt lúc chạy; số này chỉ cần lấy lúc mở trang và sau khi nhập/thêm sách.
   */
  const reindexPending = useQuery({
    queryKey: ['admin', 'books', 'reindex-pending'],
    queryFn: () => booksApi.getReindexPending(),
  })
  const pendingCount = reindexPending.data?.pending ?? 0
  const reindexRunning = reindexStatus.data?.running ?? false

  const refreshReindex = () => {
    void reindexStatus.refetch()
    void reindexPending.refetch()
  }

  // Re-index nhanh: mặc định chỉ sách chưa đồng bộ, không embedding lại cả catalog
  const reindexAll = useMutation({
    mutationFn: () => booksApi.reindexBatch(),
    onSuccess: (data) => {
      toast.success(
        'Bắt đầu re-index nhanh',
        data.message || `Đang xử lý ${data.total} cuốn sách`,
      )
      refreshReindex()
      invalidate()
    },
    onError: (error) => toast.error('Re-index thất bại', errorMessage(error)),
  })

  // Ép re-index toàn bộ: chỉ cần khi đổi mô hình embedding hoặc sửa hàng loạt nội dung
  const reindexEverything = useMutation({
    mutationFn: () => booksApi.reindexBatch(true),
    onSuccess: (data) => {
      toast.success('Bắt đầu re-index toàn bộ', data.message || `Đang xử lý ${data.total} cuốn sách`)
      refreshReindex()
      invalidate()
    },
    onError: (error) => toast.error('Re-index toàn bộ thất bại', errorMessage(error)),
  })

  // Nhập kho nhanh
  const handleQuickRestock = async () => {
    if (!restockBook) return
    setRestockLoading(true)
    try {
      // Lấy chi tiết hiện tại của sách để build payload update (endpoint admin: vẫn đọc được sách đang ẩn)
      const fullDetail = await adminApi.bookDetail(restockBook.id)
      await booksApi.update(restockBook.id, {
        title: fullDetail.title,
        isbn: fullDetail.isbn,
        description: fullDetail.description,
        imageUrl: fullDetail.imageUrl,
        price: fullDetail.price,
        quantity: Math.max(0, fullDetail.quantity + restockQty),
        publicationYear: fullDetail.publicationYear,
        authorId: fullDetail.author?.id ?? null,
        publisherId: fullDetail.publisher?.id ?? null,
        categoryId: fullDetail.category?.id ?? null,
        level: fullDetail.level,
        ageRange: fullDetail.ageRange,
        topics: fullDetail.aiMetadata?.topics,
        purposes: fullDetail.aiMetadata?.purposes,
        targetReaders: fullDetail.aiMetadata?.targetReaders,
        tags: fullDetail.aiMetadata?.tags,
        active: fullDetail.active,
      })

      toast.success(
        'Đã cập nhật tồn kho thành công',
        `"${restockBook.title}" hiện có ${formatNumber(fullDetail.quantity + restockQty)} cuốn.`,
      )
      invalidate()
      void queryClient.invalidateQueries({ queryKey: ['admin', 'dashboard'] })
      setRestockBook(null)
    } catch (err) {
      toast.error('Không thể cập nhật tồn kho', errorMessage(err))
    } finally {
      setRestockLoading(false)
    }
  }

  // Bộ lọc tồn kho đã do server xử lý, nên danh sách hiển thị đúng bằng trang API trả về.
  const displayedItems = books.data?.items ?? []

  const allItems = displayedItems
  const allSelected = allItems.length > 0 && allItems.every((b) => selectedIds.includes(b.id))

  const toggleSelectAll = () => {
    setSelectedIds(allSelected ? [] : allItems.map((b) => b.id))
  }

  const toggleSelect = (id: string) => {
    setSelectedIds((prev) => (prev.includes(id) ? prev.filter((i) => i !== id) : [...prev, id]))
  }

  const hasActiveFilters = Boolean(
    search || selectedCategory || selectedLevel || stockFilter !== 'ALL' || visibilityFilter !== 'all',
  )

  return (
    <div className="space-y-6">

      <PageHeader
        title="Kho sách"
        description="Quản lý danh mục ấn phẩm, kiểm soát tồn kho và điều khiển đồng bộ vector AI."
        actions={
          <div className="flex flex-wrap items-center gap-2">
<AdminButton
                variant="outline"
                onClick={() => setConfirmReindexAllOpen(true)}
                loading={reindexAll.isPending || reindexRunning}
                className="gap-1.5 shadow-xs rounded-xl border-primary/30 text-primary hover:bg-primary/5"
              >
                <Sparkles className="h-4 w-4 text-amber-500 animate-pulse" />
                {reindexRunning
                  ? `Đang re-index (${reindexStatus.data?.percent}%)`
                  : pendingCount > 0
                    ? `Re-index ${pendingCount} sách mới`
                    : 'Re-index nhanh tất cả'}
              </AdminButton>
            <AdminButton
              variant="outline"
              onClick={() => setImportOpen(true)}
              className="gap-1.5 shadow-xs rounded-xl"
            >
              <Upload className="h-4 w-4" /> Nhập từ file
            </AdminButton>
            <AdminButton onClick={() => openCompose('new')} className="gap-1.5 shadow-sm rounded-xl">
              <Plus className="h-4 w-4" /> Thêm sách mới
            </AdminButton>
          </div>
        }
      />

      {/* Gợi ý re-index: mỗi cuốn sách đều tốn một lượt embedding, nên chỉ đề xuất
            làm lại phần sách mới thay vì toàn bộ catalog. */}
        {pendingCount > 0 && !reindexRunning && (
          <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-amber-500/30 bg-amber-500/10 p-3.5 shadow-xs">
            <div className="flex items-center gap-2.5">
              <Sparkles className="h-4 w-4 shrink-0 text-amber-500" />
              <span className="text-xs sm:text-sm font-medium text-amber-800 dark:text-amber-200">
                Có <strong>{pendingCount}</strong> sách mới chưa đưa vào vector AI — tìm kiếm ngữ nghĩa và
                gợi ý sẽ bỏ qua các sách này.
              </span>
            </div>
            <AdminButton
              variant="outline"
              onClick={() => setConfirmReindexAllOpen(true)}
              loading={reindexAll.isPending}
              className="gap-1.5 rounded-xl border-amber-500/40 text-amber-700 hover:bg-amber-500/10 dark:text-amber-300"
            >
              <Sparkles className="h-4 w-4" /> Re-index {pendingCount} sách mới
            </AdminButton>
          </div>
        )}

        {/* Banner tiến độ Re-index nhanh toàn bộ sách */}
      {/* Dùng data?.running thay vì reindexRunning để TypeScript thu hẹp được kiểu,
            các ô bên dưới đọc thẳng reindexStatus.data. */}
        {reindexStatus.data?.running && (
        <div className="flex items-center justify-between gap-3 rounded-2xl border border-amber-500/30 bg-amber-500/10 p-3.5 shadow-xs animate-in fade-in-50 duration-200">
          <div className="flex items-center gap-2.5">
            <RefreshCw className="h-4 w-4 text-amber-500 animate-spin" />
            <span className="text-xs sm:text-sm font-medium text-amber-800 dark:text-amber-200">
              Đang re-index vector toàn bộ sách: <strong>{reindexStatus.data.processed} / {reindexStatus.data.total}</strong> cuốn ({reindexStatus.data.percent}%)
            </span>
          </div>
          <div className="w-36 bg-amber-200 dark:bg-amber-950 rounded-full h-2 overflow-hidden hidden sm:block">
            <div
              className="bg-amber-500 h-2 rounded-full transition-all duration-300"
              style={{ width: `${reindexStatus.data.percent}%` }}
            />
          </div>
        </div>
      )}

      {/* Tổng quan tồn kho — số liệu thật từ backend */}
      {stockSummary.data && (
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
          <Link
            to="/admin/books?page=1"
            onClick={() => {
              setStockFilter('OUT_OF_STOCK')
              setPage(1)
            }}
            className="rounded-2xl border border-destructive/25 bg-destructive/5 p-4 hover:bg-destructive/10 transition-colors"
          >
            <p className="text-xs font-medium text-muted-foreground">Sách đã hết hàng</p>
            <p className="text-2xl font-extrabold tabular-nums text-destructive mt-1">
              {formatNumber(stockSummary.data.outOfStock)}
            </p>
          </Link>
          <Link
            to="/admin/books?page=1"
            onClick={() => {
              setStockFilter('LOW_STOCK')
              setPage(1)
            }}
            className="rounded-2xl border border-amber-500/25 bg-amber-500/5 p-4 hover:bg-amber-500/10 transition-colors"
          >
            <p className="text-xs font-medium text-muted-foreground">Sắp hết (≤ 10 bản)</p>
            <p className="text-2xl font-extrabold tabular-nums text-amber-600 dark:text-amber-400 mt-1">
              {formatNumber(stockSummary.data.lowStock)}
            </p>
          </Link>
          <div className="rounded-2xl border bg-card p-4">
            <p className="text-xs font-medium text-muted-foreground">Giá trị tồn kho</p>
            <p className="text-2xl font-extrabold tabular-nums text-primary mt-1">
              {formatCurrency(stockSummary.data.inventoryValue)}
            </p>
          </div>
        </div>
      )}

      {/* Bộ lọc: xếp ngang thành hai hàng rõ ràng — hàng trên là tìm kiếm + thao tác,
          hàng dưới là các combobox có nhãn. Trước đây tất cả nằm chung một hàng
          không nhãn nên phải đoán ý nghĩa từ giá trị đang chọn và các ô lệch nhau
          khi co lại. */}
      <div className="rounded-2xl border bg-card p-3 shadow-xs sm:p-4">
        <div className="flex flex-col gap-2.5 sm:flex-row sm:items-center">
          {/* Ô tìm kiếm tức thì */}
          <div className="relative min-w-0 flex-1">
            <Search
              className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground"
              aria-hidden="true"
            />
            <Input
              value={search}
              onChange={(event) => {
                setSearch(event.target.value)
                setPage(1)
              }}
              placeholder="Tìm theo tiêu đề sách hoặc từ khoá…"
              className="pl-9 pr-8 h-10 rounded-xl w-full"
              aria-label="Tìm sách"
            />
            {search && (
              <button
                type="button"
                onClick={() => {
                  setSearch('')
                  setPage(1)
                }}
                className="absolute right-2.5 top-1/2 -translate-y-1/2 text-muted-foreground hover:text-foreground p-0.5"
                title="Xoá tìm kiếm"
              >
                <X className="h-3.5 w-3.5" />
              </button>
            )}
          </div>

          <div className="flex shrink-0 items-center gap-2">
            {/* Nút reset bộ lọc */}
            {hasActiveFilters && (
              <AdminButton
                variant="ghost"
                size="sm"
                onClick={() => {
                  setSearch('')
                  setSelectedCategory('')
                  setSelectedLevel('')
                  setStockFilter('ALL')
                  setVisibilityFilter('all')
                  setPage(1)
                }}
                className="h-10 px-2.5 text-xs text-muted-foreground hover:text-foreground rounded-xl"
                title="Đặt lại tất cả bộ lọc"
              >
                <RotateCcw className="h-3.5 w-3.5 mr-1" /> Reset
              </AdminButton>
            )}

            {/* Cột bắt buộc của mẫu import phải có mặt (Tiêu đề, Tác giả, NXB, Danh mục,
                Giá, Tồn kho) và "Hiển thị" phải viết bằng giá trị importer hiểu được,
                nếu không file export sẽ không import lại được. Cột báo cáo
                (Đã bán, Doanh thu, Số đơn) để nguyên vì importer bỏ qua cột lạ. */}
            <ExportCsvButton
              filename={`kho-sach-${new Date().toISOString().slice(0, 10)}.csv`}
              className="h-10 shrink-0 rounded-xl px-3 text-xs"
              headers={[
                'Tiêu đề',
                'Tác giả',
                'NXB',
                'Danh mục',
                'Giá (VND)',
                'Tồn kho',
                'Hiển thị',
                'Độ khó',
                'Đã bán',
                'Doanh thu (VND)',
                'Số đơn',
              ]}
              rows={displayedItems.map((b) => [
                b.title,
                b.author?.name ?? '',
                b.publisher?.name ?? '',
                b.category?.name ?? '',
                b.price,
                b.quantity,
                b.active ? 'Có' : 'Không',
                b.level ? String(b.level).toUpperCase() : '',
                b.unitsSold,
                b.revenue,
                b.orderCount,
              ])}
            />
          </div>
        </div>

        {/* Các combobox lọc: nhãn + select xếp ngang, tự xuống dòng khi khung hẹp */}
        <div className="mt-3 flex flex-wrap items-end gap-2 border-t pt-3">
          <FilterField label="Danh mục" htmlFor="book-filter-category" className="w-full sm:w-48">
            <Select
              id="book-filter-category"
              value={selectedCategory}
              onChange={(e) => {
                setSelectedCategory(e.target.value)
                setPage(1)
              }}
              className="h-10 rounded-xl text-xs sm:text-sm"
            >
              <option value="">Tất cả danh mục</option>
              {(categories.data ?? []).map((cat) => (
                <option key={cat.id} value={cat.id}>
                  {cat.name}
                </option>
              ))}
            </Select>
          </FilterField>

          <FilterField label="Tồn kho" htmlFor="book-filter-stock" className="w-[calc(50%-0.25rem)] sm:w-44">
            <Select
              id="book-filter-stock"
              value={stockFilter}
              onChange={(e) => {
                setStockFilter(e.target.value as StockFilter)
                setPage(1)
              }}
              className="h-10 rounded-xl text-xs sm:text-sm"
            >
              <option value="ALL">Tất cả tồn kho</option>
              <option value="IN_STOCK">Còn hàng</option>
              <option value="LOW_STOCK">Sắp hết (≤ 10)</option>
              <option value="OUT_OF_STOCK">Đã hết hàng</option>
            </Select>
          </FilterField>

          <FilterField label="Độ khó" htmlFor="book-filter-level" className="w-[calc(50%-0.25rem)] sm:w-40">
            <Select
              id="book-filter-level"
              value={selectedLevel}
              onChange={(e) => {
                setSelectedLevel(e.target.value as BookLevel | '')
                setPage(1)
              }}
              className="h-10 rounded-xl text-xs sm:text-sm"
            >
              <option value="">Tất cả độ khó</option>
              <option value="BEGINNER">Cơ bản</option>
              <option value="INTERMEDIATE">Trung bình</option>
              <option value="ADVANCED">Nâng cao</option>
              <option value="ALL_LEVELS">Chưa xếp độ khó</option>
            </Select>
          </FilterField>

          <FilterField label="Hiển thị" htmlFor="book-filter-status" className="w-[calc(50%-0.25rem)] sm:w-44">
            <Select
              id="book-filter-status"
              value={visibilityFilter}
              onChange={(e) => {
                setVisibilityFilter(e.target.value as 'all' | 'active' | 'inactive')
                setPage(1)
              }}
              className="h-10 rounded-xl text-xs sm:text-sm"
            >
              <option value="all">Tất cả (kể cả ẩn)</option>
              <option value="active">Đang mở bán</option>
              <option value="inactive">Đang ẩn</option>
            </Select>
          </FilterField>

          <FilterField label="Sắp xếp" htmlFor="book-filter-sort" className="w-full sm:w-52">
            <Select
              id="book-filter-sort"
              value={sort ?? 'newest'}
              onChange={(e) => {
                setSort(e.target.value as AdminBookListQuery['sort'])
                setPage(1)
              }}
              className="h-10 rounded-xl text-xs sm:text-sm"
            >
              <option value="newest">Mới nhất</option>
              <option value="revenue_desc">Doanh thu cao nhất</option>
              <option value="units_desc">Bán chạy nhất</option>
              <option value="revenue_asc">Doanh thu thấp nhất</option>
              <option value="units_asc">Ít bán nhất</option>
              <option value="stock_asc">Tồn kho thấp nhất</option>
              <option value="stock_desc">Tồn kho cao nhất</option>
              <option value="rating_desc">Đánh giá cao nhất</option>
              <option value="price_desc">Giá cao nhất</option>
              <option value="price_asc">Giá thấp nhất</option>
              <option value="title">Tên A–Z</option>
            </Select>
          </FilterField>
        </div>
      </div>

      {/* Thanh tác vụ hàng loạt (Bulk Selection) */}
      {selectedIds.length > 0 && (
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 rounded-2xl border border-primary/30 bg-primary/5 p-4 shadow-xs animate-in fade-in-50 duration-200">
          <div className="flex items-center gap-2">
            <span className="flex h-6 w-6 items-center justify-center rounded-full bg-primary text-xs font-bold text-primary-foreground">
              {selectedIds.length}
            </span>
            <span className="text-sm font-semibold text-primary">Sách đã được chọn</span>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <AdminButton
              variant="outline"
              size="sm"
              onClick={() => selectedIds.forEach((id) => reindex.mutate(id))}
              loading={reindex.isPending}
              className="text-xs rounded-xl"
            >
              <RefreshCw className="h-3.5 w-3.5 mr-1" /> Re-index vector AI
            </AdminButton>
            <AdminButton
              variant="destructive"
              size="sm"
              onClick={() => setPendingBulkDelete(true)}
              className="text-xs rounded-xl"
            >
              <Trash2 className="h-3.5 w-3.5 mr-1" /> Xoá đã chọn
            </AdminButton>
            <AdminButton
              variant="ghost"
              size="sm"
              onClick={() => setSelectedIds([])}
              className="text-xs rounded-xl"
            >
              Bỏ chọn
            </AdminButton>
          </div>
        </div>
      )}

      {/* Nội dung danh sách */}
      {books.isLoading ? (
        <TableSkeleton />
      ) : books.isError ? (
        <ErrorState error={books.error} onRetry={() => books.refetch()} />
      ) : displayedItems.length === 0 ? (
        <EmptyState
          title="Không tìm thấy cuốn sách nào"
          description={
            hasActiveFilters
              ? 'Thử thay đổi từ khoá tìm kiếm hoặc chuyển sang bộ lọc danh mục/kho khác.'
              : 'Kho hàng chưa có sách nào. Hãy thêm sách mới đầu tiên.'
          }
        />
      ) : (
        <div className="space-y-4">
          {/* Desktop Table View */}
          <div className="hidden md:block rounded-2xl border bg-card overflow-hidden shadow-2xs">
            <Table>
              <TableHeader className="bg-muted/40">
                <TableRow>
                  <TableHead className="w-10">
                    <input
                      type="checkbox"
                      checked={allSelected}
                      onChange={toggleSelectAll}
                      aria-label="Chọn tất cả sách trên trang"
                      className="h-4 w-4 rounded border-input text-primary cursor-pointer"
                    />
                  </TableHead>
                  <TableHead className="font-bold min-w-[260px]">Sách</TableHead>
                  <TableHead className="font-bold text-right whitespace-nowrap">Giá bán</TableHead>
                  <TableHead className="font-bold whitespace-nowrap">Tồn kho</TableHead>
                  <TableHead className="font-bold text-right whitespace-nowrap">Đã bán</TableHead>
                  <TableHead className="font-bold text-right whitespace-nowrap">Doanh thu</TableHead>
                  <TableHead className="text-right font-bold min-w-[120px]">Thao tác</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {displayedItems.map((book) => {
                  const isSelected = selectedIds.includes(book.id)
                  const isLowStock = book.quantity <= 10 && book.quantity > 0
                  const isOutStock = book.quantity <= 0

                  return (
                    <TableRow
                      key={book.id}
                      className={cn(
                        'hover:bg-muted/30 transition-colors',
                        isSelected && 'bg-primary/[0.03]',
                      )}
                    >
                      <TableCell>
                        <input
                          type="checkbox"
                          checked={isSelected}
                          onChange={() => toggleSelect(book.id)}
                          aria-label={`Chọn sách ${book.title}`}
                          className="h-4 w-4 rounded border-input text-primary cursor-pointer"
                        />
                      </TableCell>

                      {/* Bìa, tên, tác giả, NXB, danh mục, năm xuất bản — gộp vào một ô để bảng
                          thoáng; trạng thái ẩn hiện bằng thẻ nhỏ cạnh tiêu đề. */}
                      <TableCell>
                        <div className="flex items-center gap-3 max-w-[420px]">
                          <div className="relative h-14 w-10 shrink-0 overflow-hidden rounded-md border border-border/80 bg-muted/60 shadow-2xs">
                            <ImageWithFallback
                              src={book.imageUrl}
                              alt={book.title}
                              className="h-full w-full object-cover"
                              fallback={<BookOpen className="h-4 w-4 m-auto text-muted-foreground/60" />}
                            />
                          </div>
                          <div className="min-w-0 flex-1">
                            <div className="flex items-center gap-1.5">
                              <Link
                                to={`/books/${book.slug || book.id}`}
                                className="font-semibold text-sm text-foreground hover:text-primary transition-colors line-clamp-1 leading-snug"
                                title={book.title}
                              >
                                {book.title}
                              </Link>
                              {!book.active && (
                                <span
                                  className="shrink-0 rounded border border-slate-300 border-slate-300 bg-slate-100 px-1 py-px text-[10px] font-semibold text-slate-600 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300"
                                  title="Sách đang ẩn, khách không thấy trên cửa hàng"
                                >
                                  Ẩn
                                </span>
                              )}
                            </div>
                            <div className="mt-1 flex flex-wrap items-center gap-x-1.5 gap-y-0.5 text-[11px] text-muted-foreground">
                              <span className="truncate">
                                {book.author?.name ?? 'Tác giả'}
                                {book.publisher?.name ? ` · ${book.publisher.name}` : ''}
                              </span>
                              {book.category?.name && (
                                <span className="rounded bg-muted/60 px-1.5 py-px font-medium">
                                  {book.category.name}
                                </span>
                              )}
                              {book.publicationYear && <span>· {book.publicationYear}</span>}
                            </div>
                          </div>
                        </div>
                      </TableCell>

                      {/* Giá bán */}
                      <TableCell className="font-bold text-sm text-primary">
                        {formatCurrency(book.price)}
                      </TableCell>

                      {/* Tồn kho & Nút Nhập kho nhanh */}
                      <TableCell>
                        <div className="flex items-center gap-2">
                          <span
                            className={cn(
                              'text-xs font-bold tabular-nums',
                              isOutStock
                                ? 'text-rose-600'
                                : isLowStock
                                  ? 'text-amber-600'
                                  : 'text-foreground',
                            )}
                          >
                            {formatNumber(book.quantity)} {isOutStock ? '(Hết)' : 'quyển'}
                          </span>

                          <button
                            type="button"
                            onClick={() => {
                              setRestockBook(book)
                              setRestockQty(10)
                            }}
                            className="rounded-md border border-border/80 bg-muted/40 px-1.5 py-0.5 text-[10px] font-semibold text-muted-foreground hover:bg-primary/10 hover:text-primary hover:border-primary/30 transition-colors cursor-pointer"
                            title="Nhập thêm tồn kho nhanh"
                          >
                            +Nhập
                          </button>
                        </div>
                      </TableCell>

                      {/* Đã bán — số thật từ order_items của các đơn không huỷ */}
                      <TableCell className="text-right">
                        {book.unitsSold > 0 ? (
                          <div>
                            <div className="text-sm font-bold tabular-nums text-foreground">
                              {formatNumber(book.unitsSold)}
                            </div>
                            <div className="text-[11px] text-muted-foreground">
                              {formatNumber(book.orderCount)} đơn
                            </div>
                          </div>
                        ) : (
                          <span className="text-sm text-muted-foreground">—</span>
                        )}
                      </TableCell>

                      {/* Doanh thu */}
                      <TableCell className="text-right">
                        {book.revenue > 0 ? (
                          <span className="text-sm font-semibold tabular-nums text-emerald-600 dark:text-emerald-400">
                            {formatCurrency(book.revenue)}
                          </span>
                        ) : (
                          <span className="text-sm text-muted-foreground">—</span>
                        )}
                      </TableCell>

                      {/* Trạng thái hiển thị ("Hiển thị" / "Độ khó") đã gộp vào ô Sách và tab
                          đang bộ lọc, nên không còn hai cột riêng ở đây. */}

                      {/* Thao tác */}
                      <TableCell className="text-right">
                        <div className="flex items-center justify-end gap-1">
                          <AdminButton
                            variant="ghost"
                            size="icon"
                            aria-label="Reindex"
                            title="Đồng bộ vector AI"
                            disabled={reindex.isPending}
                            onClick={() => reindex.mutate(book.id)}
                            className="h-8 w-8 text-blue-600 hover:bg-blue-50 dark:hover:bg-blue-950/40 rounded-lg"
                          >
                            <RefreshCw className="h-4 w-4" />
                          </AdminButton>
                          {/* Xem trước cửa hàng nằm trong popup sửa sách, không cần ở cột
                              thao tác nữa — cột này giữ lại để bảng thoáng. */}
                          <AdminButton
                            variant="ghost"
                            size="icon"
                            aria-label="Sửa"
                            title="Chỉnh sửa thông tin sách"
                            onClick={() => openCompose(book.id)}
                            className="h-8 w-8 rounded-lg"
                          >
                            <Pencil className="h-4 w-4" />
                          </AdminButton>
                          <AdminButton
                            variant="ghost"
                            size="icon"
                            aria-label="Xoá"
                            title="Xoá sách khỏi danh mục"
                            onClick={() => setPendingDelete(book.id)}
                            className="h-8 w-8 text-destructive hover:bg-destructive/10 rounded-lg"
                          >
                            <Trash2 className="h-4 w-4" />
                          </AdminButton>
                        </div>
                      </TableCell>
                    </TableRow>
                  )
                })}
              </TableBody>
            </Table>
          </div>

          {/* Mobile Card List */}
          <div className="divide-y rounded-2xl border bg-card md:hidden overflow-hidden shadow-2xs">
            {displayedItems.map((book) => {
              const isSelected = selectedIds.includes(book.id)
              const isOutStock = book.quantity <= 0

              return (
                <div key={book.id} className={cn('p-4 space-y-3', isSelected && 'bg-primary/[0.03]')}>
                  <div className="flex items-start gap-3">
                    <input
                      type="checkbox"
                      checked={isSelected}
                      onChange={() => toggleSelect(book.id)}
                      aria-label={`Chọn sách ${book.title}`}
                      className="h-4 w-4 rounded border-input text-primary shrink-0 mt-1 cursor-pointer"
                    />

                    <div className="relative h-16 w-12 shrink-0 overflow-hidden rounded-md border border-border/80 bg-muted/60">
                      <ImageWithFallback
                        src={book.imageUrl}
                        alt={book.title}
                        className="h-full w-full object-cover"
                        fallback={<BookOpen className="h-5 w-5 m-auto text-muted-foreground/60" />}
                      />
                    </div>

                    <div className="min-w-0 flex-1 space-y-1">
                      <Link
                        to={`/books/${book.slug || book.id}`}
                        className="font-bold text-sm text-foreground line-clamp-2 hover:text-primary"
                      >
                        {book.title}
                      </Link>
                      <div className="flex items-center justify-between text-xs text-muted-foreground">
                        <span>{book.author?.name ?? 'Tác giả'} · {book.category?.name ?? 'Danh mục'}</span>
                        <StatusBadge status={book.active ? 'ACTIVE' : 'INACTIVE'} />
                      </div>
                      {book.unitsSold > 0 && (
                        <div className="flex items-center justify-between text-xs">
                          <span className="text-muted-foreground">
                            Đã bán <strong className="text-foreground">{formatNumber(book.unitsSold)}</strong> ·{' '}
                            {formatNumber(book.orderCount)} đơn
                          </span>
                          <span className="font-semibold text-emerald-600 dark:text-emerald-400">
                            {formatCurrency(book.revenue)}
                          </span>
                        </div>
                      )}
                      <div className="flex items-center justify-between pt-0.5">
                        <span className="font-bold text-sm text-primary">{formatCurrency(book.price)}</span>
                        <StatusBadge status={book.level} />
                      </div>
                    </div>
                  </div>

                  {/* Footer Mobile: Kho & Nút */}
                  <div className="flex items-center justify-between pt-2 border-t border-border/50 text-xs">
                    <div className="flex items-center gap-1.5">
                      <span className={cn('font-semibold', isOutStock ? 'text-destructive' : 'text-muted-foreground')}>
                        Kho: {formatNumber(book.quantity)} {isOutStock ? '(Hết)' : 'quyển'}
                      </span>
                      <button
                        type="button"
                        onClick={() => {
                          setRestockBook(book)
                          setRestockQty(10)
                        }}
                        className="rounded border border-border/80 bg-muted/40 px-1 text-[10px] text-primary"
                      >
                        +Nhập
                      </button>
                    </div>

                    <div className="flex items-center gap-1">
                      <AdminButton
                        variant="ghost"
                        size="sm"
                        className="h-7 px-2 text-blue-600 rounded-lg"
                        onClick={() => reindex.mutate(book.id)}
                        title="Đồng bộ vector"
                      >
                        <RefreshCw className="h-3.5 w-3.5" />
                      </AdminButton>
                      <AdminButton
                        variant="ghost"
                        size="sm"
                        className="h-7 px-2 rounded-lg"
                        onClick={() => openCompose(book.id)}
                      >
                        <Pencil className="h-3.5 w-3.5 mr-1" /> Sửa
                      </AdminButton>
                      <AdminButton
                        variant="ghost"
                        size="sm"
                        className="h-7 px-2 text-destructive rounded-lg"
                        onClick={() => setPendingDelete(book.id)}
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </AdminButton>
                    </div>
                  </div>
                </div>
              )
            })}
          </div>

          {books.data && (
            <Pagination
              page={books.data.page}
              totalPages={books.data.totalPages}
              totalElements={books.data.totalElements}
              onPageChange={handlePageChange}
            />
          )}
        </div>
      )}

      {/* Modal Nhập kho nhanh (Quick Restock Dialog) */}
      <Dialog
        open={Boolean(restockBook)}
        onClose={() => setRestockBook(null)}
        title="Nhập thêm tồn kho nhanh"
      >
        {restockBook && (
          <div className="space-y-4 pt-1">
            <div className="flex items-center gap-3 rounded-xl bg-muted/30 p-3 border border-border/60">
              <div className="relative h-14 w-10 shrink-0 overflow-hidden rounded border border-border/80">
                <ImageWithFallback
                  src={restockBook.imageUrl}
                  alt={restockBook.title}
                  className="h-full w-full object-cover"
                  fallback={<BookOpen className="h-4 w-4 m-auto text-muted-foreground/60" />}
                />
              </div>
              <div className="min-w-0 flex-1">
                <p className="font-bold text-xs sm:text-sm text-foreground line-clamp-1">{restockBook.title}</p>
                <p className="text-xs text-muted-foreground mt-0.5">
                  Tồn kho hiện tại: <strong className="text-foreground">{formatNumber(restockBook.quantity)} quyển</strong>
                </p>
              </div>
            </div>

            <div className="space-y-2">
              <label htmlFor="restock-qty" className="text-xs font-semibold text-foreground block">
                Số lượng nhập thêm:
              </label>
              <div className="flex items-center gap-2">
                <Input
                  id="restock-qty"
                  type="number"
                  min="1"
                  value={restockQty}
                  onChange={(e) => setRestockQty(Math.max(1, Number(e.target.value) || 1))}
                  className="h-10 rounded-xl font-bold"
                />
              </div>

              {/* Nút cộng số lượng nhanh */}
              <div className="flex items-center gap-1.5 pt-1">
                <span className="text-[11px] text-muted-foreground">Tăng nhanh:</span>
                {[5, 10, 20, 50, 100].map((qty) => (
                  <button
                    key={qty}
                    type="button"
                    onClick={() => setRestockQty(qty)}
                    className={cn(
                      'px-2 py-0.5 text-xs rounded-md border border-border/70 hover:bg-muted font-medium transition-colors cursor-pointer',
                      restockQty === qty && 'bg-primary text-primary-foreground border-primary font-bold',
                    )}
                  >
                    +{qty}
                  </button>
                ))}
              </div>

              <p className="text-[11px] text-muted-foreground mt-2">
                Sau khi lưu, tồn kho mới sẽ là:{' '}
                <strong className="text-primary font-bold">
                  {formatNumber(restockBook.quantity + restockQty)} cuốn
                </strong>
                .
              </p>
            </div>

            <div className="flex justify-end gap-2 pt-3 border-t border-border/60">
              <AdminButton variant="ghost" onClick={() => setRestockBook(null)} className="rounded-xl">
                Huỷ
              </AdminButton>
              <AdminButton
                variant="default"
                loading={restockLoading}
                onClick={handleQuickRestock}
                className="rounded-xl font-semibold px-4"
              >
                Xác nhận nhập kho
              </AdminButton>
            </div>
          </div>
        )}
      </Dialog>

      {/* Xác nhận xoá đơn lẻ */}
      <ConfirmDialog
        open={pendingDelete != null}
        title="Xoá sách này?"
        description="Sách sẽ bị xoá vĩnh viễn khỏi hệ thống và không thể khôi phục. Các đơn hàng đã phát sinh vẫn giữ thông tin sách."
        confirmLabel="Xác nhận xoá"
        destructive
        loading={remove.isPending}
        onConfirm={() => pendingDelete && remove.mutate(pendingDelete)}
        onClose={() => setPendingDelete(null)}
      />

      {/* Xác nhận xoá hàng loạt */}
      <ConfirmDialog
        open={pendingBulkDelete}
        title={`Xoá ${selectedIds.length} sách đã chọn?`}
        description="Các sách được chọn sẽ bị xoá vĩnh viễn, không thể khôi phục. Đơn hàng đã phát sinh vẫn giữ thông tin sách."
        confirmLabel="Xác nhận xoá"
        destructive
        loading={remove.isPending}
        onConfirm={() => {
          selectedIds.forEach((id) => remove.mutate(id))
          setPendingBulkDelete(false)
        }}
        onClose={() => setPendingBulkDelete(false)}
      />

      {/* Biểu mẫu thêm/sửa sách dạng popup đè lên danh sách (mở theo `?compose=`). */}
      {compose && (
        <BookFormDialog
          bookId={compose === 'new' ? null : compose}
          onClose={closeCompose}
        />
      )}

      {/* Xác nhận re-index: mặc định chỉ sách chưa đồng bộ, có tuỳ chọn ép làm
          lại toàn bộ khi thật sự cần (đổi mô hình embedding, sửa hàng loạt nội dung). */}
      <ConfirmDialog
        open={confirmReindexAllOpen}
        title={
          pendingCount > 0
            ? `Re-index ${pendingCount} sách mới chưa đồng bộ?`
            : 'Re-index toàn bộ kho sách?'
        }
        description={
          pendingCount > 0
            ? `Chỉ ${pendingCount} cuốn chưa có vector được tính lại và đẩy lên Qdrant theo lô. ` +
              `Tổng catalog đang có ${reindexPending.data?.eligible ?? 0} cuốn đủ điều kiện index, ` +
              'nên bỏ qua phần đã có vector sẽ nhanh hơn và tiết kiệm hạn mức embedding.'
            : 'Mọi sách đã có vector nên lần này sẽ tính lại toàn bộ catalog theo lô ' +
              '(50 cuốn/lần). Chỉ cần làm khi đổi mô hình embedding hoặc sửa nội dung hàng loạt.'
        }
        confirmLabel={pendingCount > 0 ? `Re-index ${pendingCount} sách mới` : 'Re-index toàn bộ'}
        loading={reindexAll.isPending || reindexEverything.isPending}
        onConfirm={() => {
          reindexAll.mutate(undefined, {
            onSettled: () => setConfirmReindexAllOpen(false),
          })
        }}
        onClose={() => setConfirmReindexAllOpen(false)}
      >
        {pendingCount > 0 && (
          <button
            type="button"
            onClick={() => {
              setConfirmReindexAllOpen(false)
              setConfirmReindexAllOpen2(true)
            }}
            className="text-xs text-muted-foreground underline-offset-2 hover:underline"
          >
            Không phải chỉ sách mới? Re-index toàn bộ {reindexPending.data?.eligible ?? 0} cuốn
          </button>
        )}
      </ConfirmDialog>

      {/* Ép re-index toàn bộ: hỏi riêng vì tốn nhiều hạn mức embedding hơn hẳn. */}
      <ConfirmDialog
        open={confirmReindexAllOpen2}
        title={`Re-index toàn bộ ${reindexPending.data?.eligible ?? 0} cuốn sách?`}
        description="Mọi cuốn sẽ được tính toán lại vector ngữ nghĩa và đồng bộ lên Qdrant theo lô. Dùng khi đổi mô hình embedding hoặc vừa sửa nội dung hàng loạt."
        confirmLabel="Re-index toàn bộ"
        loading={reindexEverything.isPending}
        onConfirm={() => {
          reindexEverything.mutate(undefined, {
            onSettled: () => setConfirmReindexAllOpen2(false),
          })
        }}
        onClose={() => setConfirmReindexAllOpen2(false)}
      />

      {/* Nhập sách hàng loạt từ CSV/Excel/JSON */}
      <BulkImportDialog
        open={importOpen}
        onClose={() => setImportOpen(false)}
        resource="books"
        displayName="Sách"
        columns={IMPORT_COLUMNS}
        onImported={() => {
          invalidateAfterImport()
          setPage(1)
        }}
      />
    </div>
  )
}
