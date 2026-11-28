import { useEffect, useRef, useState, type DragEvent, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  BookOpen,
  ChevronLeft,
  ChevronRight,
  Coins,
  Eye,
  Image,
  Link2,
  Loader2,
  Pencil,
  PlusCircle,
  Save,
  Sparkles,
  Trash2,
  UploadCloud,
} from 'lucide-react'
import { booksApi } from '@/api/books.ts'
import { adminApi } from '@/api/admin.ts'
import { mediaApi } from '@/api/media.ts'
import { authorsApi, categoriesApi, publishersApi } from '@/api/catalog.ts'
import { errorMessage } from '@/api/client.ts'
import { fieldErrorsFrom } from '@/lib/api-error.ts'
import { optimizeCloudinaryUrl } from '@/lib/cloudinary.ts'
import { formatCurrency, formatCompactVnd, numberToVietnameseWords } from '@/lib/format.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { BOOK_LEVELS, type BookLevel, type BookUpsertRequest } from '@/types/catalog.ts'
import { bookSchema, collectFieldErrors, type FieldErrors } from '@/lib/validation.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { Alert } from '@/features/shared/ui/Alert.tsx'
import { AdminButton } from '@/features/admin/ui/AdminButton.tsx'
import { StorefrontPreviewDialog } from '@/features/admin/components/StorefrontPreviewDialog.tsx'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/features/shared/ui/Card.tsx'
import { Dialog } from '@/features/shared/ui/Dialog.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { Field } from '@/features/shared/ui/Field.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { PageSpinner } from '@/features/shared/ui/Spinner.tsx'
import { Select } from '@/features/shared/ui/Select.tsx'
import { Textarea } from '@/features/shared/ui/Textarea.tsx'
import { cn } from '@/lib/utils.ts'

interface BookFormState {
  title: string
  isbn: string
  description: string
  imageUrl: string
  imagePublicId: string
  price: string
  quantity: string
  publicationYear: string
  authorId: string
  publisherId: string
  categoryId: string
  level: BookLevel | ''
  ageRange: string
  topics: string
  purposes: string
  targetReaders: string
  tags: string
  active: boolean
}

const EMPTY: BookFormState = {
  title: '',
  isbn: '',
  description: '',
  imageUrl: '',
  imagePublicId: '',
  price: '0',
  quantity: '10',
  publicationYear: String(new Date().getFullYear()),
  authorId: '',
  publisherId: '',
  categoryId: '',
  level: '',
  ageRange: 'Tất cả',
  topics: '',
  purposes: '',
  targetReaders: '',
  tags: '',
  active: true,
}

function splitList(value: string): string[] {
  return value
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean)
}

const COMMON_PRICES = [59000, 89000, 120000, 180000, 250000, 350000]
const AGE_PRESETS = ['Tất cả', '6+', '12+', '16+', '18+']

type TabKey = 'basic' | 'pricing' | 'media' | 'ai'

interface TabItem {
  key: TabKey
  label: string
  icon: typeof BookOpen
  description: string
}

const TABS: TabItem[] = [
  { key: 'basic', label: '1. Xuất bản & Định danh', icon: BookOpen, description: 'Tiêu đề, ISBN, Tác giả, Nhà xuất bản, Danh mục' },
  { key: 'pricing', label: '2. Giá bán & Tồn kho', icon: Coins, description: 'Giá tiền số hoá, Đơn vị đọc, Số lượng kho, Mở bán' },
  { key: 'media', label: '3. Mô tả & Hình ảnh bìa', icon: Image, description: 'Ảnh bìa xem trước real-time, Tóm tắt nội dung & Mục lục' },
  { key: 'ai', label: '4. Metadata AI & Tìm kiếm', icon: Sparkles, description: 'Gợi ý AI, Độ khó, Độ tuổi, Chủ đề, Độc giả' },
]

/**
 * Biểu mẫu tạo/sửa sách dạng popup, mở đè lên trang danh sách sách (Admin).
 *
 * <p>Trước đây là một trang riêng (`/admin/books/new`, `/admin/books/:id/edit`) nên
 * mỗi lần sửa đều phải rời khỏi danh sách, mất ngữ cảnh lọc/tìm kiếm và phải quay
 * lại. Nay trạng thái mở/đóng do URL điều khiển (`?compose=new|id`) nên admin sửa
 * xong trở lại đúng danh sách, bấm nút "quay lại" của trình duyệt cũng chỉ đóng
 * popup. Bố cục bên trong giữ nguyên wizard 4 tab:
 * - Tổ chức theo 4 Tab chuyên biệt giúp giảm tải thông tin, không phải cuộn 800 dòng.
 * - Thanh thao tác ghim ở đáy popup giúp lưu hoặc huỷ ở bất kỳ bước nào.
 * - Kiểm tra lỗi trường nhập và hiển thị chấm đỏ báo hiệu ngay trên tab bị lỗi.
 * - Hỗ trợ tự sinh ISBN, gợi ý metadata AI, số hoá đọc tiền tiếng Việt.
 */
export function BookFormDialog({
  bookId,
  onClose,
}: {
  /** `null` = tạo mới; có giá trị = sửa sách đó. */
  bookId: string | null
  onClose: () => void
}) {
  const id = bookId
  const isEdit = Boolean(id)
  const queryClient = useQueryClient()
  const toast = useToast()

  const [activeTab, setActiveTab] = useState<TabKey>('basic')
  const [form, setForm] = useState<BookFormState>(EMPTY)
  const [errors, setErrors] = useState<FieldErrors>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [imagePreviewError, setImagePreviewError] = useState(false)
  const [showManualUrl, setShowManualUrl] = useState(false)
  const [isDraggingCover, setIsDraggingCover] = useState(false)
  const [previewOpen, setPreviewOpen] = useState(false)
  const fileInputRef = useRef<HTMLInputElement>(null)

  const detail = useQuery({
    queryKey: ['admin', 'books', 'detail', id ?? ''],
    queryFn: () => adminApi.bookDetail(id as string),
    enabled: isEdit,
  })

  const categories = useQuery({ queryKey: queryKeys.categories, queryFn: categoriesApi.list })
  const authors = useQuery({
    queryKey: queryKeys.authors({ size: 100 }),
    queryFn: () => authorsApi.search({ size: 100 }),
  })
  const publishers = useQuery({
    queryKey: queryKeys.publishers({ size: 100 }),
    queryFn: () => publishersApi.search({ size: 100 }),
  })

  useEffect(() => {
    if (detail.data) {
      const book = detail.data
      setForm({
        title: book.title,
        isbn: book.isbn ?? '',
        description: book.description ?? '',
        imageUrl: book.imageUrl ?? '',
        imagePublicId: book.imagePublicId ?? '',
        price: String(book.price),
        quantity: String(book.quantity),
        publicationYear: book.publicationYear ? String(book.publicationYear) : '',
        authorId: book.author?.id ?? '',
        publisherId: book.publisher?.id ?? '',
        categoryId: book.category?.id ?? '',
        level: book.level ?? '',
        ageRange: book.ageRange ?? '',
        topics: book.aiMetadata?.topics?.join(', ') ?? '',
        purposes: book.aiMetadata?.purposes?.join(', ') ?? '',
        targetReaders: book.aiMetadata?.targetReaders?.join(', ') ?? '',
        tags: book.aiMetadata?.tags?.join(', ') ?? '',
        active: book.active,
      })
    }
  }, [detail.data])

  const setField = <K extends keyof BookFormState>(field: K, value: BookFormState[K]) => {
    setForm((current) => ({ ...current, [field]: value }))
    if (field === 'imageUrl') {
      setImagePreviewError(false)
    }
  }

  const uploadCover = useMutation({
    mutationFn: (file: File) => mediaApi.upload(file, 'books'),
    onSuccess: (res) => {
      setForm((current) => ({
        ...current,
        imageUrl: res.url,
        imagePublicId: res.publicId,
      }))
      setImagePreviewError(false)
      setErrors((prev) => {
        if (!prev.imageUrl) return prev
        const next = { ...prev }
        delete next.imageUrl
        return next
      })
      toast.success('Đã tải ảnh bìa lên Cloudinary')
    },
    onError: (error) => {
      toast.error('Tải ảnh bìa thất bại', errorMessage(error))
    },
  })

  const handleCoverFile = (file?: File | null) => {
    if (!file) return
    const allowed = ['image/jpeg', 'image/jpg', 'image/png', 'image/webp']
    if (file.type && !allowed.includes(file.type.toLowerCase())) {
      toast.error('Định dạng ảnh không hợp lệ', 'Chỉ hỗ trợ tệp JPG, PNG hoặc WebP.')
      return
    }
    if (file.size > 5 * 1024 * 1024) {
      toast.error('Ảnh quá lớn', 'Dung lượng ảnh tối đa là 5MB.')
      return
    }
    uploadCover.mutate(file)
  }

  const handleCoverDrop = (event: DragEvent<HTMLDivElement>) => {
    event.preventDefault()
    setIsDraggingCover(false)
    const file = event.dataTransfer.files?.[0]
    handleCoverFile(file)
  }

  // Tăng nhanh giá tiền
  const handleAddPrice = (delta: number) => {
    const current = Math.max(0, Number(form.price) || 0)
    setField('price', String(current + delta))
  }

  // Thêm 3 số 0 (nhân 1.000)
  const handleMultiplyThousand = () => {
    const current = Math.max(0, Number(form.price) || 0)
    if (current > 0 && current < 100000) {
      setField('price', String(current * 1000))
    }
  }

  // Tăng nhanh số lượng kho
  const handleAddQuantity = (delta: number) => {
    const current = Math.max(0, Number(form.quantity) || 0)
    setField('quantity', String(current + delta))
  }

  // Tự động gợi ý metadata AI từ tên và danh mục
  const handleSuggestAiMetadata = () => {
    if (!form.title.trim()) {
      toast.error('Thiếu tiêu đề sách', 'Vui lòng nhập Tiêu đề sách trước để hệ thống gợi ý metadata AI.')
      return
    }
    const catName = categories.data?.find((c) => c.id === form.categoryId)?.name ?? ''
    const words = form.title
      .replace(/[^\p{L}\p{N}\s]/gu, ' ')
      .toLowerCase()
      .split(/\s+/)
      .filter((w) => w.length > 2 && !['cho', 'các', 'những', 'của', 'trong', 'với', 'và', 'học', 'sách'].includes(w))

    const suggestedTopics = Array.from(new Set([catName.toLowerCase(), ...words].filter(Boolean))).slice(0, 4).join(', ')
    const suggestedPurposes = 'học tập, nghiên cứu, áp dụng thực tế công việc'
    const suggestedReaders = 'sinh viên, lập trình viên, chuyên viên phát triển'
    const suggestedTags = words.slice(0, 3).concat(['chuyên sâu', 'thực chiến']).join(', ')

    setForm((curr) => ({
      ...curr,
      topics: curr.topics ? curr.topics : suggestedTopics,
      purposes: curr.purposes ? curr.purposes : suggestedPurposes,
      targetReaders: curr.targetReaders ? curr.targetReaders : suggestedReaders,
      tags: curr.tags ? curr.tags : suggestedTags,
    }))
    toast.success('Đã gợi ý bộ Metadata AI', 'Dựa trên tiêu đề và phân loại sách.')
  }

  const numericPrice = Number(form.price) || 0

  const mutation = useMutation({
    mutationFn: (payload: BookUpsertRequest) =>
      isEdit ? booksApi.update(id as string, payload) : booksApi.create(payload),
    onSuccess: (book) => {
      toast.success(
        isEdit ? 'Đã cập nhật sách thành công' : 'Đã tạo sách mới thành công',
        `"${book.title}" đã được lưu vào hệ thống.`,
      )
      void queryClient.invalidateQueries({ queryKey: ['books'] })
      void queryClient.invalidateQueries({ queryKey: ['admin', 'books'] })
      void queryClient.invalidateQueries({ queryKey: ['admin', 'dashboard'] })
      onClose()
    },
    onError: (error) => {
      setErrors(fieldErrorsFrom(error))
      setFormError(errorMessage(error))
      toast.error(isEdit ? 'Cập nhật sách thất bại' : 'Tạo sách thất bại', errorMessage(error))
    },
  })

  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    setFormError(null)
    const result = collectFieldErrors(bookSchema, {
      title: form.title,
      price: Number(form.price),
      quantity: Number(form.quantity),
      isbn: form.isbn,
      description: form.description,
      imageUrl: form.imageUrl,
      publicationYear: form.publicationYear ? Number(form.publicationYear) : null,
      ageRange: form.ageRange,
    })

    if (!result.success) {
      setErrors(result.errors)
      toast.error('Dữ liệu biểu mẫu chưa hợp lệ', 'Vui lòng kiểm tra các trường bị lỗi.')

      // Tự động chuyển tab đến tab có trường lỗi đầu tiên
      if (result.errors.title || result.errors.isbn || result.errors.publicationYear) {
        setActiveTab('basic')
      } else if (result.errors.price || result.errors.quantity) {
        setActiveTab('pricing')
      } else if (result.errors.imageUrl || result.errors.description) {
        setActiveTab('media')
      }
      return
    }

    setErrors({})
    mutation.mutate({
      title: form.title,
      price: Number(form.price),
      quantity: Number(form.quantity),
      isbn: form.isbn || null,
      description: form.description || null,
      imageUrl: form.imageUrl.trim(),
      imagePublicId: form.imagePublicId || null,
      publicationYear: form.publicationYear ? Number(form.publicationYear) : null,
      authorId: form.authorId || null,
      publisherId: form.publisherId || null,
      categoryId: form.categoryId || null,
      level: form.level || null,
      ageRange: form.ageRange || null,
      topics: splitList(form.topics),
      purposes: splitList(form.purposes),
      targetReaders: splitList(form.targetReaders),
      tags: splitList(form.tags),
      active: form.active,
    })
  }

  // Kiểm tra lỗi theo từng tab để hiển thị cảnh báo đỏ
  const tabErrors: Record<TabKey, boolean> = {
    basic: Boolean(errors.title || errors.isbn || errors.publicationYear),
    pricing: Boolean(errors.price || errors.quantity),
    media: Boolean(errors.imageUrl || errors.description),
    ai: Boolean(errors.level || errors.ageRange),
  }

  if (isEdit && detail.isLoading) {
    return (
      <Dialog open onClose={onClose} title="Đang tải thông tin sách…" className="max-w-2xl">
        <PageSpinner label="Đang tải thông tin sách…" />
      </Dialog>
    )
  }
  if (isEdit && detail.isError) {
    return (
      <Dialog open onClose={onClose} title="Không tải được thông tin sách" className="max-w-2xl">
        <ErrorState error={detail.error} onRetry={() => detail.refetch()} />
      </Dialog>
    )
  }

  return (
    <Dialog
      open
      onClose={onClose}
      className="flex max-h-[92dvh] w-[calc(100%-0.5rem)] max-w-5xl flex-col overflow-hidden p-4 sm:w-[calc(100%-2rem)] sm:p-5"
      scrollable={false}
      title={
        <div className="flex items-start gap-3">
          <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-primary/10 text-primary">
            {isEdit ? <Pencil className="h-4 w-4" /> : <PlusCircle className="h-4 w-4" />}
          </span>
          <div className="min-w-0">
            <span className="block truncate text-base font-bold leading-tight">
              {isEdit ? form.title || 'Chỉnh sửa sách' : 'Thêm sách mới vào hệ thống'}
            </span>
            <span className="block text-xs font-normal text-muted-foreground">
              {isEdit
                ? 'Cập nhật thông tin xuất bản, định giá số hoá và metadata AI'
                : 'Nhập thông tin xuất bản, định giá số hoá và metadata AI'}
            </span>
          </div>
        </div>
      }
    >
      <form onSubmit={onSubmit} className="flex min-h-0 flex-1 flex-col" noValidate>
        {/* Thanh thao tác ghim trên đầu vùng cuộn: luôn tầm tay dù đang cuộn form */}
        <div className="flex items-center justify-between gap-2 rounded-xl border border-border/60 bg-muted/20 px-3 py-2.5">
          <p className="hidden text-xs text-muted-foreground sm:block">
            Nhấn <kbd className="rounded border bg-background px-1">Esc</kbd> để đóng, dữ liệu
            danh sách bên dưới không mất.
          </p>
          <div className="ml-auto flex items-center gap-2">
            {isEdit && (
              <AdminButton
                type="button"
                variant="outline"
                size="sm"
                onClick={() => setPreviewOpen(true)}
                className="gap-1.5 rounded-xl border-border/80 text-xs hover:bg-muted"
                title="Xem trước hiển thị trên cửa hàng"
              >
                <Eye className="h-3.5 w-3.5 text-primary" />
                <span>Xem trên web</span>
              </AdminButton>
            )}
            <AdminButton
              type="button"
              variant="default"
              loading={mutation.isPending}
              onClick={onSubmit}
              className="gap-1.5 rounded-xl font-semibold shadow-sm px-4"
            >
              <Save className="h-4 w-4" />
              <span>{isEdit ? 'Lưu thay đổi' : 'Tạo sách mới'}</span>
            </AdminButton>
          </div>
        </div>

        <div className="mt-3 min-h-0 flex-1 overflow-y-auto">
          {formError && <Alert variant="destructive">{formError}</Alert>}

        {/* Tab Navigation Bar */}
        <div className="flex items-center gap-1.5 overflow-x-auto pb-1 no-scrollbar border-b border-border/70">
          {TABS.map((tab) => {
            const active = activeTab === tab.key
            const Icon = tab.icon
            const hasError = tabErrors[tab.key]

            return (
              <button
                key={tab.key}
                type="button"
                onClick={() => setActiveTab(tab.key)}
                className={cn(
                  'relative flex items-center gap-2 px-4 py-2.5 text-xs sm:text-sm font-semibold rounded-xl whitespace-nowrap transition-all duration-200 cursor-pointer',
                  active
                    ? 'bg-primary text-primary-foreground shadow-xs'
                    : 'text-muted-foreground hover:text-foreground hover:bg-muted/60',
                )}
              >
                <Icon className="h-4 w-4 shrink-0" />
                <span>{tab.label}</span>
                {hasError && (
                  <span className="h-2 w-2 rounded-full bg-rose-500 animate-pulse" title="Có trường bị lỗi" />
                )}
              </button>
            )
          })}
        </div>

        {/* ========================================================================= */}
        {/* TAB 1: THÔNG TIN CƠ BẢN & ĐỊNH DANH */}
        {/* ========================================================================= */}
        {activeTab === 'basic' && (
          <Card className="rounded-2xl border border-border/80 shadow-xs animate-in fade-in-50 duration-200">
            <CardHeader className="border-b border-border/60 bg-muted/20">
              <CardTitle className="text-base font-bold flex items-center gap-2">
                <BookOpen className="h-4 w-4 text-primary" /> Thông tin xuất bản &amp; Định danh
              </CardTitle>
              <CardDescription>
                Các thuộc tính xuất bản chính xác giúp người mua dễ dàng tìm kiếm và xác định đúng ấn bản.
              </CardDescription>
            </CardHeader>
            <CardContent className="p-6 grid gap-5 grid-cols-1 md:grid-cols-2">
              <Field
                label="Tiêu đề sách"
                htmlFor="title"
                error={errors.title}
                required
                tooltip="Tên chính thức của sách hiển thị trên toàn hệ thống và phục vụ tìm kiếm."
                hint="Nên viết hoa đúng chính tả chữ cái đầu, theo chuẩn bìa sách gốc."
                className="md:col-span-2"
              >
                <Input
                  id="title"
                  value={form.title}
                  onChange={(e) => setField('title', e.target.value)}
                  placeholder="Ví dụ: Clean Architecture - Kiến Trúc Phần Mềm Sạch"
                  className="h-10 rounded-xl font-medium"
                />
              </Field>

              <Field
                label="Mã định danh ISBN-13"
                htmlFor="isbn"
                error={errors.isbn}
                tooltip="Mã số tiêu chuẩn quốc tế cho sách (13 chữ số: 978-604-...). Duy nhất trong hệ thống."
                hint="Định dạng chuẩn 13 số. Bỏ trống nếu sách chưa có ISBN."
              >
                <Input
                  id="isbn"
                  value={form.isbn}
                  onChange={(e) => setField('isbn', e.target.value)}
                  placeholder="Ví dụ: 978-604-58-1234-5"
                  className="h-10 rounded-xl font-mono text-xs"
                />
              </Field>

              <Field
                label="Năm xuất bản"
                htmlFor="publicationYear"
                error={errors.publicationYear}
                tooltip="Năm phát hành chính thức của ấn bản sách này."
              >
                <Input
                  id="publicationYear"
                  type="number"
                  min={1900}
                  max={2100}
                  value={form.publicationYear}
                  onChange={(e) => setField('publicationYear', e.target.value)}
                  placeholder="Ví dụ: 2024"
                  className="h-10 rounded-xl"
                />
              </Field>

              <Field label="Tác giả" htmlFor="authorId" error={errors.authorId} required>
                <Select
                  id="authorId"
                  value={form.authorId}
                  onChange={(e) => setField('authorId', e.target.value)}
                  className="h-10 rounded-xl"
                >
                  <option value="">-- Chọn tác giả --</option>
                  {(authors.data?.items ?? []).map((author) => (
                    <option key={author.id} value={author.id}>
                      {author.name}
                    </option>
                  ))}
                </Select>
              </Field>

              <Field label="Nhà xuất bản" htmlFor="publisherId" error={errors.publisherId}>
                <Select
                  id="publisherId"
                  value={form.publisherId}
                  onChange={(e) => setField('publisherId', e.target.value)}
                  className="h-10 rounded-xl"
                >
                  <option value="">-- Chọn nhà xuất bản --</option>
                  {(publishers.data?.items ?? []).map((pub) => (
                    <option key={pub.id} value={pub.id}>
                      {pub.name}
                    </option>
                  ))}
                </Select>
              </Field>

              <Field label="Danh mục thể loại" htmlFor="categoryId" error={errors.categoryId} required className="md:col-span-2">
                <Select
                  id="categoryId"
                  value={form.categoryId}
                  onChange={(e) => setField('categoryId', e.target.value)}
                  className="h-10 rounded-xl"
                >
                  <option value="">-- Chọn danh mục sách --</option>
                  {(categories.data ?? []).map((cat) => (
                    <option key={cat.id} value={cat.id}>
                      {cat.name}
                    </option>
                  ))}
                </Select>
              </Field>

              <div className="md:col-span-2 flex justify-end pt-4 border-t border-border/60">
                <AdminButton
                  type="button"
                  variant="default"
                  onClick={() => setActiveTab('pricing')}
                  className="gap-1.5 rounded-xl"
                >
                  <span>Tiếp tục: Định giá & Kho vận</span>
                  <ChevronRight className="h-4 w-4" />
                </AdminButton>
              </div>
            </CardContent>
          </Card>
        )}

        {/* ========================================================================= */}
        {/* TAB 2: ĐỊNH GIÁ SỐ HOÁ & KHO VẬN */}
        {/* ========================================================================= */}
        {activeTab === 'pricing' && (
          <Card className="rounded-2xl border border-border/80 shadow-xs animate-in fade-in-50 duration-200">
            <CardHeader className="border-b border-border/60 bg-muted/20">
              <CardTitle className="text-base font-bold flex items-center gap-2">
                <Coins className="h-4 w-4 text-primary" /> Định giá số hoá &amp; Quản trị kho
              </CardTitle>
              <CardDescription>
                Giá tiền được tự động đọc thành chữ tiếng Việt giúp bạn loại bỏ hoàn toàn nhầm lẫn về số lượng chữ số 0.
              </CardDescription>
            </CardHeader>
            <CardContent className="p-6 space-y-6">
              <div className="grid gap-6 grid-cols-1 lg:grid-cols-3">
                {/* Giá tiền */}
                <div className="space-y-3 lg:col-span-2">
                  <Field
                    label="Giá niêm yết bán lẻ (VND)"
                    htmlFor="price"
                    error={errors.price}
                    required
                    tooltip="Giá bán lẻ áp dụng cho khách hàng khi đặt mua trên website."
                  >
                    <div className="relative">
                      <Input
                        id="price"
                        type="number"
                        min={0}
                        step={1000}
                        value={form.price}
                        onChange={(e) => setField('price', e.target.value)}
                        placeholder="Ví dụ: 185000"
                        className="pr-12 h-11 text-base font-bold rounded-xl"
                      />
                      <span className="pointer-events-none absolute inset-y-0 right-3.5 flex items-center text-xs font-bold text-muted-foreground">
                        VNĐ
                      </span>
                    </div>
                  </Field>

                  {/* Bảng đọc tiền Việt */}
                  <div className="rounded-xl border border-primary/20 bg-primary/5 p-4 space-y-2">
                    <div className="flex items-center justify-between text-xs">
                      <span className="text-muted-foreground">Hiển thị website:</span>
                      <div className="flex items-center gap-2">
                        <strong className="text-base font-extrabold text-primary">{formatCurrency(numericPrice)}</strong>
                        <span className="rounded-md bg-primary/15 px-2 py-0.5 text-xs font-bold text-primary">
                          {formatCompactVnd(numericPrice)}
                        </span>
                      </div>
                    </div>
                    <p className="text-xs text-muted-foreground pt-1 border-t border-primary/10">
                      Bằng chữ: <strong className="text-foreground italic">{numberToVietnameseWords(numericPrice)}</strong>
                    </p>

                    {/* Phím tắt tăng nhanh */}
                    <div className="flex flex-wrap items-center gap-1.5 pt-2">
                      <span className="text-[11px] text-muted-foreground">Cộng nhanh:</span>
                      {[10000, 50000, 100000, 500000].map((delta) => (
                        <button
                          key={delta}
                          type="button"
                          onClick={() => handleAddPrice(delta)}
                          className="rounded-lg border border-border bg-background px-2.5 py-0.5 text-xs font-medium text-foreground hover:bg-muted transition-colors cursor-pointer"
                        >
                          +{delta / 1000}k
                        </button>
                      ))}
                      {numericPrice > 0 && numericPrice < 100000 && (
                        <button
                          type="button"
                          onClick={handleMultiplyThousand}
                          className="rounded-lg border border-primary/30 bg-primary/10 px-2 py-0.5 text-xs font-bold text-primary hover:bg-primary/20 transition-colors cursor-pointer"
                        >
                          +000
                        </button>
                      )}
                    </div>

                    {/* Mức giá chuẩn */}
                    <div className="flex flex-wrap items-center gap-1.5 pt-1">
                      <span className="text-[11px] text-muted-foreground">Chuẩn:</span>
                      {COMMON_PRICES.map((p) => (
                        <button
                          key={p}
                          type="button"
                          onClick={() => setField('price', String(p))}
                          className={cn(
                            'rounded-lg px-2 py-0.5 text-[11px] font-medium transition-colors cursor-pointer',
                            numericPrice === p
                              ? 'bg-primary text-primary-foreground font-bold'
                              : 'border border-border bg-background text-muted-foreground hover:text-foreground',
                          )}
                        >
                          {formatCurrency(p)}
                        </button>
                      ))}
                    </div>
                  </div>
                </div>

                {/* Kho hàng */}
                <div className="space-y-4 lg:col-span-1">
                  <Field
                    label="Số lượng trong kho"
                    htmlFor="quantity"
                    error={errors.quantity}
                    required
                    tooltip="Số lượng thực tế sẵn sàng giao khi khách đặt."
                  >
                    <Input
                      id="quantity"
                      type="number"
                      min={0}
                      value={form.quantity}
                      onChange={(e) => setField('quantity', e.target.value)}
                      placeholder="10"
                      className="h-11 font-bold text-base rounded-xl"
                    />
                  </Field>

                  <div className="flex items-center gap-1.5">
                    <span className="text-[11px] text-muted-foreground">Thêm kho:</span>
                    {[5, 10, 20, 50].map((qty) => (
                      <button
                        key={qty}
                        type="button"
                        onClick={() => handleAddQuantity(qty)}
                        className="rounded-md border border-border px-2 py-0.5 text-xs hover:bg-muted font-medium cursor-pointer"
                      >
                        +{qty}
                      </button>
                    ))}
                  </div>

                  {/* Kích hoạt mở bán */}
                  <div className="rounded-xl border border-border/80 bg-muted/20 p-4 space-y-2">
                    <div className="flex items-center gap-2.5">
                      <input
                        id="book-active"
                        type="checkbox"
                        checked={form.active}
                        onChange={(e) => setField('active', e.target.checked)}
                        className="h-4 w-4 rounded border-input text-primary cursor-pointer"
                      />
                      <label htmlFor="book-active" className="text-xs font-bold text-foreground cursor-pointer">
                        Mở bán trên website
                      </label>
                    </div>
                    <p className="text-[11px] text-muted-foreground">
                      Nếu bỏ tick, sách sẽ ở trạng thái ẩn và khách hàng không thể tìm kiếm hoặc đặt mua.
                    </p>
                  </div>
                </div>
              </div>

              <div className="flex justify-between pt-4 border-t border-border/60">
                <AdminButton
                  type="button"
                  variant="outline"
                  onClick={() => setActiveTab('basic')}
                  className="gap-1.5 rounded-xl"
                >
                  <ChevronLeft className="h-4 w-4" />
                  <span>Bước trước: Thông tin xuất bản</span>
                </AdminButton>
                <AdminButton
                  type="button"
                  variant="default"
                  onClick={() => setActiveTab('media')}
                  className="gap-1.5 rounded-xl"
                >
                  <span>Tiếp tục: Ảnh & Mô tả</span>
                  <ChevronRight className="h-4 w-4" />
                </AdminButton>
              </div>
            </CardContent>
          </Card>
        )}

        {/* ========================================================================= */}
        {/* TAB 3: MÔ TẢ & HÌNH ẢNH BÌA */}
        {/* ========================================================================= */}
        {activeTab === 'media' && (
          <Card className="rounded-2xl border border-border/80 shadow-xs animate-in fade-in-50 duration-200">
            <CardHeader className="border-b border-border/60 bg-muted/20">
              <CardTitle className="text-base font-bold flex items-center gap-2">
                <Image className="h-4 w-4 text-primary" /> Mô tả nội dung &amp; Hình ảnh bìa
              </CardTitle>
              <CardDescription>
                Cung cấp hình ảnh trực quan tỉ lệ 3:4 và mô tả chi tiết để phục vụ tìm kiếm ngữ nghĩa RAG.
              </CardDescription>
            </CardHeader>
            <CardContent className="p-6 space-y-6">
              {/* Upload ảnh bìa & Preview */}
              <div className="grid grid-cols-1 md:grid-cols-3 gap-6 items-start">
                <div className="md:col-span-2 space-y-3">
                  <Field
                    label="Ảnh bìa sách"
                    htmlFor="book-cover-file"
                    error={errors.imageUrl}
                    tooltip="Tải ảnh trực tiếp lên Cloudinary (JPG, PNG, WebP tối đa 5MB)."
                  >
                    <input
                      ref={fileInputRef}
                      id="book-cover-file"
                      type="file"
                      accept="image/jpeg,image/png,image/webp"
                      className="sr-only"
                      onChange={(e) => {
                        handleCoverFile(e.target.files?.[0])
                        e.target.value = ''
                      }}
                    />
                    <div
                      onDragOver={(e) => {
                        e.preventDefault()
                        setIsDraggingCover(true)
                      }}
                      onDragLeave={() => setIsDraggingCover(false)}
                      onDrop={handleCoverDrop}
                      onClick={() => !uploadCover.isPending && fileInputRef.current?.click()}
                      role="button"
                      tabIndex={0}
                      onKeyDown={(e) => {
                        if ((e.key === 'Enter' || e.key === ' ') && !uploadCover.isPending) {
                          e.preventDefault()
                          fileInputRef.current?.click()
                        }
                      }}
                      className={cn(
                        'flex flex-col items-center justify-center gap-2 rounded-2xl border-2 border-dashed px-4 py-6 text-center transition-colors cursor-pointer',
                        isDraggingCover
                          ? 'border-primary bg-primary/5'
                          : 'border-border/80 bg-muted/20 hover:border-primary/60 hover:bg-muted/40',
                        uploadCover.isPending && 'pointer-events-none opacity-70',
                      )}
                    >
                      {uploadCover.isPending ? (
                        <>
                          <Loader2 className="h-7 w-7 animate-spin text-primary" />
                          <p className="text-xs font-semibold text-foreground">
                            Đang tải ảnh lên Cloudinary…
                          </p>
                        </>
                      ) : (
                        <>
                          <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-primary/10 text-primary">
                            <UploadCloud className="h-5 w-5" />
                          </div>
                          <div className="space-y-0.5">
                            <p className="text-xs font-semibold text-foreground">
                              Chọn ảnh từ máy hoặc kéo thả vào đây
                            </p>
                            <p className="text-[11px] text-muted-foreground">
                              Hỗ trợ JPG, PNG, WebP • Tối đa 5MB • Tự động lưu trên Cloudinary
                            </p>
                          </div>
                        </>
                      )}
                    </div>
                  </Field>

                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <button
                      type="button"
                      onClick={() => setShowManualUrl((prev) => !prev)}
                      className="inline-flex items-center gap-1.5 rounded-lg border border-border/80 px-2.5 py-1 text-[11px] font-medium text-muted-foreground hover:bg-muted hover:text-foreground transition-colors cursor-pointer"
                    >
                      <Link2 className="h-3.5 w-3.5" />
                      <span>{showManualUrl ? 'Ẩn ô dán link ngoài' : 'Hoặc dán link ảnh ngoài'}</span>
                    </button>

                    {form.imageUrl && (
                      <button
                        type="button"
                        onClick={() =>
                          setForm((current) => ({
                            ...current,
                            imageUrl: '',
                            imagePublicId: '',
                          }))
                        }
                        className="inline-flex items-center gap-1 rounded-lg px-2 py-1 text-[11px] font-medium text-rose-600 hover:bg-rose-500/10 transition-colors cursor-pointer"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                        <span>Xoá ảnh bìa</span>
                      </button>
                    )}
                  </div>

                  {showManualUrl && (
                    <div className="space-y-1.5 rounded-xl border border-border/70 bg-muted/20 p-3">
                      <label htmlFor="imageUrl" className="block text-[11px] font-semibold text-muted-foreground">
                        Đường dẫn ảnh ngoài (URL)
                      </label>
                      <Input
                        id="imageUrl"
                        value={form.imageUrl}
                        onChange={(e) => {
                          const next = e.target.value
                          setForm((current) => ({
                            ...current,
                            imageUrl: next,
                            imagePublicId: next === current.imageUrl ? current.imagePublicId : '',
                          }))
                          setImagePreviewError(false)
                        }}
                        placeholder="https://..."
                        className="h-9 rounded-lg text-xs font-mono"
                      />
                    </div>
                  )}
                </div>

                {/* Preview Bìa */}
                <div className="md:col-span-1 flex flex-col items-center">
                  <span className="text-xs font-semibold text-muted-foreground mb-2 block">
                    Khung xem trước (Tỉ lệ 3:4)
                  </span>
                  <div className="relative h-44 w-32 overflow-hidden rounded-xl border-2 border-border/80 bg-muted/40 shadow-xs flex items-center justify-center">
                    {form.imageUrl && !imagePreviewError ? (
                      <img
                        src={optimizeCloudinaryUrl(form.imageUrl, 400) ?? undefined}
                        alt="Bìa sách"
                        onError={() => setImagePreviewError(true)}
                        className="h-full w-full object-cover"
                      />
                    ) : (
                      <div className="p-3 text-center text-muted-foreground space-y-1">
                        <BookOpen className="h-6 w-6 mx-auto opacity-50" />
                        <span className="text-[10px] block">Chưa có ảnh hoặc ảnh lỗi</span>
                      </div>
                    )}
                  </div>
                </div>
              </div>

              {/* Mô tả */}
              <Field
                label="Mô tả nội dung sách &amp; Mục lục tóm tắt"
                htmlFor="description"
                error={errors.description}
                tooltip="Mô tả càng chi tiết sẽ giúp Trợ lý AI và Vector Search hiểu sâu và gợi ý chính xác hơn cho khách hàng."
              >
                <Textarea
                  id="description"
                  value={form.description}
                  onChange={(e) => setField('description', e.target.value)}
                  placeholder="Giới thiệu nội dung sách, bài học cốt lõi, mục lục các chương..."
                  rows={8}
                  className="rounded-xl leading-relaxed text-sm"
                />
              </Field>

              <div className="flex justify-between pt-4 border-t border-border/60">
                <AdminButton
                  type="button"
                  variant="outline"
                  onClick={() => setActiveTab('pricing')}
                  className="gap-1.5 rounded-xl"
                >
                  <ChevronLeft className="h-4 w-4" />
                  <span>Bước trước: Giá & Kho vận</span>
                </AdminButton>
                <AdminButton
                  type="button"
                  variant="default"
                  onClick={() => setActiveTab('ai')}
                  className="gap-1.5 rounded-xl"
                >
                  <span>Tiếp tục: Metadata AI & Vector</span>
                  <ChevronRight className="h-4 w-4" />
                </AdminButton>
              </div>
            </CardContent>
          </Card>
        )}

        {/* ========================================================================= */}
        {/* TAB 4: METADATA AI & TÌM KIẾM NGỮ NGHĨA */}
        {/* ========================================================================= */}
        {activeTab === 'ai' && (
          <Card className="rounded-2xl border border-primary/30 bg-card shadow-xs animate-in fade-in-50 duration-200">
            <CardHeader className="border-b border-border/60 bg-muted/20">
              <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                <div>
                  <CardTitle className="text-base font-bold flex items-center gap-2">
                    <Sparkles className="h-4 w-4 text-primary" /> Metadata AI &amp; Tìm kiếm ngữ nghĩa
                  </CardTitle>
                  <CardDescription>
                    Bộ dữ liệu phục vụ embedding vector sang Qdrant để Trợ lý AI Novera tư vấn chuẩn xác.
                  </CardDescription>
                </div>
                <AdminButton
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={handleSuggestAiMetadata}
                  className="gap-1.5 rounded-xl border-primary/30 text-primary hover:bg-primary/10"
                >
                  <Sparkles className="h-3.5 w-3.5" />
                  <span>Tự động gợi ý bằng AI</span>
                </AdminButton>
              </div>
            </CardHeader>
            <CardContent className="p-6 space-y-5">
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-5">
                <Field label="Cấp độ kiến thức (Level)" htmlFor="level" error={errors.level}>
                  <Select
                    id="level"
                    value={form.level}
                    onChange={(e) => setField('level', e.target.value as BookLevel)}
                    className="h-10 rounded-xl"
                  >
                    <option value="">-- Mặc định --</option>
                    {BOOK_LEVELS.map((level) => (
                      <option key={level} value={level}>
                        {level}
                      </option>
                    ))}
                  </Select>
                </Field>

                <Field label="Độ tuổi phù hợp" htmlFor="ageRange" error={errors.ageRange}>
                  <Input
                    id="ageRange"
                    value={form.ageRange}
                    onChange={(e) => setField('ageRange', e.target.value)}
                    placeholder="Ví dụ: 16+, Tất cả"
                    className="h-10 rounded-xl"
                  />
                  <div className="flex gap-1.5 pt-1.5">
                    {AGE_PRESETS.map((preset) => (
                      <button
                        key={preset}
                        type="button"
                        onClick={() => setField('ageRange', preset)}
                        className={cn(
                          'rounded-md px-2 py-0.5 text-xs font-medium border cursor-pointer',
                          form.ageRange === preset ? 'bg-primary text-primary-foreground border-primary' : 'bg-muted border-border',
                        )}
                      >
                        {preset}
                      </button>
                    ))}
                  </div>
                </Field>
              </div>

              <Field
                label="Chủ đề kiến thức chính (Topics)"
                htmlFor="topics"
                hint="Ngăn cách các chủ đề bằng dấu phẩy (,)"
              >
                <Input
                  id="topics"
                  value={form.topics}
                  onChange={(e) => setField('topics', e.target.value)}
                  placeholder="Ví dụ: lập trình, backend, microservices, cloud"
                  className="h-10 rounded-xl"
                />
              </Field>

              <Field
                label="Mục đích đọc (Purposes)"
                htmlFor="purposes"
                hint="Ví dụ: học tập, luyện thi, đi làm, nghiên cứu"
              >
                <Input
                  id="purposes"
                  value={form.purposes}
                  onChange={(e) => setField('purposes', e.target.value)}
                  placeholder="Ví dụ: nâng cao kỹ năng, phục vụ công việc"
                  className="h-10 rounded-xl"
                />
              </Field>

              <Field
                label="Đối tượng độc giả mục tiêu (Target Readers)"
                htmlFor="targetReaders"
                hint="Ví dụ: sinh viên CNTT, lập trình viên junior, kiến trúc sư phần mềm"
              >
                <Input
                  id="targetReaders"
                  value={form.targetReaders}
                  onChange={(e) => setField('targetReaders', e.target.value)}
                  placeholder="Ví dụ: lập trình viên, học sinh, người đi làm"
                  className="h-10 rounded-xl"
                />
              </Field>

              <Field
                label="Thẻ tìm kiếm (Tags)"
                htmlFor="tags"
                hint="Các từ khoá ngắn để tăng độ phủ tìm kiếm"
              >
                <Input
                  id="tags"
                  value={form.tags}
                  onChange={(e) => setField('tags', e.target.value)}
                  placeholder="Ví dụ: bestseller, kinh điển, công nghệ"
                  className="h-10 rounded-xl"
                />
              </Field>

              <div className="flex justify-between pt-4 border-t border-border/60">
                <AdminButton
                  type="button"
                  variant="outline"
                  onClick={() => setActiveTab('media')}
                  className="gap-1.5 rounded-xl"
                >
                  <ChevronLeft className="h-4 w-4" />
                  <span>Bước trước: Ảnh & Mô tả</span>
                </AdminButton>
                <AdminButton
                  type="submit"
                  variant="default"
                  loading={mutation.isPending}
                  className="gap-1.5 rounded-xl font-bold px-6 shadow-sm"
                >
                  <Save className="h-4 w-4" />
                  <span>{isEdit ? 'Hoàn tất & Cập nhật' : 'Hoàn tất & Tạo sách'}</span>
                </AdminButton>
              </div>
            </CardContent>
          </Card>
        )}
        </div>
      </form>

      {/* Khung xem trước cửa hàng: nằm trên cùng popup form (Dialog tự xếp tầng
          theo thứ tự mở), nên đóng khung xem trước không làm mất dữ liệu đang nhập. */}
      <StorefrontPreviewDialog
        open={previewOpen}
        url={`/books/${id}`}
        title={form.title || 'Sách'}
        onClose={() => setPreviewOpen(false)}
      />
    </Dialog>
  )
}
