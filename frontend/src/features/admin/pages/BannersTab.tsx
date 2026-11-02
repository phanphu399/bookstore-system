import { useState, type DragEvent, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { GripVertical, Pencil, Plus, Trash2 } from 'lucide-react'
import { bannersApi } from '@/api/banners.ts'
import { errorMessage } from '@/api/client.ts'
import { fieldErrorsFrom } from '@/lib/api-error.ts'
import {
  BANNER_LAYOUT_LABELS,
  BANNER_POSITION_LABELS,
  BANNER_SCRIM_CENTER,
  BANNER_SCRIM_LEFT,
  BANNER_TONE_LABELS,
  bannerToneBg,
  bannerLayoutOf,
} from '@/lib/banner.ts'
import { cn } from '@/lib/utils.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { Button } from '@/features/shared/ui/Button.tsx'
import { ConfirmDialog } from '@/features/shared/ui/ConfirmDialog.tsx'
import { Dialog } from '@/features/shared/ui/Dialog.tsx'
import { EmptyState } from '@/features/shared/ui/EmptyState.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { Field } from '@/features/shared/ui/Field.tsx'
import { ImageWithFallback } from '@/features/shared/ui/ImageWithFallback.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { Select } from '@/features/shared/ui/Select.tsx'
import { TableSkeleton } from '@/features/shared/ui/Skeleton.tsx'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/features/shared/ui/Table.tsx'
import { Textarea } from '@/features/shared/ui/Textarea.tsx'
import { Badge } from '@/features/shared/ui/Badge.tsx'
import { fromLocalInput, toLocalInput } from '@/features/admin/pages/vouchers/voucher-admin-utils.ts'
import type { FieldErrors } from '@/lib/validation.ts'
import type { BannerResponse, BannerUpsertInput } from '@/types/banner.ts'

interface FormState {
  title: string
  eyebrow: string
  description: string
  ctaLabel: string
  ctaHref: string
  position: string
  tone: string
  layout: string
  imageUrl: string
  videoUrl: string
  isVideoMuted: boolean
  sortOrder: string
  active: boolean
  startsAt: string
  endsAt: string
}

const EMPTY: FormState = {
  title: '',
  eyebrow: '',
  description: '',
  ctaLabel: '',
  ctaHref: '',
  position: 'HERO',
  tone: 'indigo',
  layout: 'SPLIT',
  imageUrl: '',
  videoUrl: '',
  isVideoMuted: true,
  sortOrder: '0',
  active: true,
  startsAt: '',
  endsAt: '',
}

const POSITION_OPTIONS = Object.entries(BANNER_POSITION_LABELS)
const TONE_OPTIONS = Object.entries(BANNER_TONE_LABELS)
const LAYOUT_OPTIONS = Object.entries(BANNER_LAYOUT_LABELS)

/** Trạng thái hiển thị của banner theo cờ active + khung thời gian. */
function bannerStatus(banner: BannerResponse): { label: string; className: string } {
  if (!banner.active) return { label: 'Tắt', className: 'bg-muted text-muted-foreground' }
  const now = Date.now()
  if (banner.startsAt && Date.parse(banner.startsAt) > now) {
    return { label: 'Chưa tới hạn', className: 'bg-amber-500/15 text-amber-700 dark:text-amber-400' }
  }
  if (banner.endsAt && Date.parse(banner.endsAt) < now) {
    return { label: 'Hết hạn', className: 'bg-destructive/10 text-destructive' }
  }
  return { label: 'Đang chạy', className: 'bg-emerald-500/15 text-emerald-700 dark:text-emerald-400' }
}

function Checkbox({
  id,
  checked,
  onChange,
  label,
  hint,
}: {
  id: string
  checked: boolean
  onChange: (checked: boolean) => void
  label: string
  hint?: string
}) {
  return (
    <label
      htmlFor={id}
      className="flex cursor-pointer items-start gap-2.5 rounded-lg border border-border/70 p-3 transition-colors hover:bg-muted/40"
    >
      <input
        id={id}
        type="checkbox"
        checked={checked}
        onChange={(event) => onChange(event.target.checked)}
        className="mt-0.5 h-4 w-4 shrink-0 accent-primary"
      />
      <span className="min-w-0">
        <span className="block text-sm font-medium">{label}</span>
        {hint && <span className="block text-xs leading-relaxed text-muted-foreground">{hint}</span>}
      </span>
    </label>
  )
}

/**
 * Quản trị banner trang chủ (V61) — chữ + màu preset + link + ảnh URL.
 * Dữ liệu hiển thị ra storefront qua GET /api/banners (public, có lọc khung giờ).
 *
 * Nằm trong tab "Banner" của trang Giao diện & nội dung để admin sửa toàn bộ nội dung
 * trang chủ ở một chỗ duy nhất.
 */
export function BannersTab() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const [editing, setEditing] = useState<BannerResponse | null>(null)
  const [open, setOpen] = useState(false)
  const [form, setForm] = useState<FormState>(EMPTY)
  const [errors, setErrors] = useState<FieldErrors>({})
  const [pendingDelete, setPendingDelete] = useState<BannerResponse | null>(null)
  const [positionFilter, setPositionFilter] = useState('')
  const [dragIndex, setDragIndex] = useState<number | null>(null)

  const banners = useQuery({
    queryKey: [...queryKeys.banners, 'admin'],
    queryFn: bannersApi.adminList,
    retry: false,
  })

  const invalidate = () => void queryClient.invalidateQueries({ queryKey: queryKeys.banners })

  const save = useMutation({
    mutationFn: () => {
      const payload: BannerUpsertInput = {
        title: form.title.trim(),
        eyebrow: form.eyebrow.trim() || null,
        description: form.description.trim() || null,
        ctaLabel: form.ctaLabel.trim() || null,
        ctaHref: form.ctaHref.trim() || null,
        position: form.position,
        tone: form.tone,
        layout: form.layout,
        imageUrl: form.imageUrl.trim() || null,
        videoUrl: form.videoUrl.trim() || null,
        isVideoMuted: form.isVideoMuted,
        sortOrder: Number(form.sortOrder) || 0,
        active: form.active,
        startsAt: form.startsAt ? fromLocalInput(form.startsAt) : null,
        endsAt: form.endsAt ? fromLocalInput(form.endsAt) : null,
      }
      return editing ? bannersApi.update(editing.id, payload) : bannersApi.create(payload)
    },
    onSuccess: () => {
      toast.success(editing ? 'Đã cập nhật banner' : 'Đã tạo banner')
      setOpen(false)
      invalidate()
    },
    onError: (error) => {
      setErrors(fieldErrorsFrom(error))
      toast.error('Không lưu được', errorMessage(error))
    },
  })

  const remove = useMutation({
    mutationFn: (id: string) => bannersApi.remove(id),
    onSuccess: () => {
      toast.success('Đã xoá banner')
      setPendingDelete(null)
      invalidate()
    },
    onError: (error) => {
      setPendingDelete(null)
      toast.error('Không xoá được', errorMessage(error))
    },
  })

  const reorder = useMutation({
    mutationFn: (ids: string[]) => bannersApi.reorder(ids),
    onSuccess: () => {
      setDragIndex(null)
      toast.success('Đã cập nhật thứ tự banner')
      invalidate()
    },
    onError: (error) => {
      setDragIndex(null)
      toast.error('Không sắp xếp được', errorMessage(error))
    },
  })

  const openCreate = () => {
    setEditing(null)
    setForm(EMPTY)
    setErrors({})
    setOpen(true)
  }

  const openEdit = (banner: BannerResponse) => {
    setEditing(banner)
    setForm({
      title: banner.title,
      eyebrow: banner.eyebrow ?? '',
      description: banner.description ?? '',
      ctaLabel: banner.ctaLabel ?? '',
      ctaHref: banner.ctaHref ?? '',
      position: banner.position,
      tone: banner.tone,
      layout: bannerLayoutOf(banner),
      imageUrl: banner.imageUrl ?? '',
      videoUrl: banner.videoUrl ?? '',
      isVideoMuted: banner.isVideoMuted ?? true,
      sortOrder: String(banner.sortOrder),
      active: banner.active,
      startsAt: toLocalInput(banner.startsAt),
      endsAt: toLocalInput(banner.endsAt),
    })
    setErrors({})
    setOpen(true)
  }

  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    const nextErrors: FieldErrors = {}
    
    const href = form.ctaHref.trim()
    if (href && !href.startsWith('/') && !/^https?:\/\//i.test(href)) {
      nextErrors.ctaHref = "Link nút phải bắt đầu bằng '/' (nội bộ) hoặc http(s)://"
    }
    if (
      form.startsAt &&
      form.endsAt &&
      !(new Date(form.endsAt).getTime() > new Date(form.startsAt).getTime())
    ) {
      nextErrors.endsAt = 'Thời gian kết thúc phải sau thời gian bắt đầu'
    }
    if (Object.keys(nextErrors).length > 0) {
      setErrors(nextErrors)
      return
    }
    setErrors({})
    save.mutate()
  }

  const rows = (banners.data ?? []).filter(
    (banner) => !positionFilter || banner.position === positionFilter,
  )

  // Kéo thả để sắp xếp lại thứ tự trong danh sách đang lọc; lưu theo thứ tự mới.
  const onDragStart = (index: number) => setDragIndex(index)
  const onDragOver = (event: DragEvent<HTMLTableRowElement>) => event.preventDefault()
  const onDrop = (targetIndex: number) => {
    if (dragIndex == null || dragIndex === targetIndex) {
      setDragIndex(null)
      return
    }
    const reordered = [...rows]
    const [moved] = reordered.splice(dragIndex, 1)
    reordered.splice(targetIndex, 0, moved)
    reorder.mutate(reordered.map((banner) => banner.id))
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <p className="text-sm text-muted-foreground">
          Kéo thả để sắp xếp thứ tự. Trang chủ ép cứng tối đa 2 SIDE và 4 WIDE hiển thị
          cùng lúc (theo thứ tự); HERO xoay slider. Lượt xem/bấm được đếm tự động từ trang chủ.
        </p>
        <div className="flex items-center gap-2">
          <Select
            value={positionFilter}
            onChange={(event) => setPositionFilter(event.target.value)}
            aria-label="Lọc theo vị trí"
            className="h-9 w-44"
          >
            <option value="">Tất cả vị trí</option>
            {POSITION_OPTIONS.map(([value, label]) => (
              <option key={value} value={value}>
                {label}
              </option>
            ))}
          </Select>
          <Button onClick={openCreate}>
            <Plus className="h-4 w-4" /> Thêm banner
          </Button>
        </div>
      </div>

      {banners.isLoading ? (
        <TableSkeleton />
      ) : banners.isError ? (
        <ErrorState error={banners.error} onRetry={() => banners.refetch()} />
      ) : rows.length === 0 ? (
        <EmptyState
          title="Chưa có banner nào"
          description="Tạo banner đầu tiên để trang chủ có khối HERO/SIDE/WIDE riêng."
        />
      ) : (
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead className="w-8" aria-label="Kéo để sắp xếp" />
              <TableHead>Tiêu đề</TableHead>
              <TableHead className="hidden md:table-cell">Ảnh</TableHead>
              <TableHead>Vị trí</TableHead>
              <TableHead className="hidden lg:table-cell">Màu / Bố cục</TableHead>
              <TableHead className="hidden sm:table-cell">Thứ tự</TableHead>
              <TableHead>Trạng thái</TableHead>
              <TableHead className="hidden xl:table-cell text-right">Lượt xem</TableHead>
              <TableHead className="hidden xl:table-cell text-right">Lượt bấm</TableHead>
              <TableHead className="text-right">Thao tác</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {rows.map((banner, index) => {
              const status = bannerStatus(banner)
              return (
                <TableRow
                  key={banner.id}
                  draggable
                  onDragStart={() => onDragStart(index)}
                  onDragOver={onDragOver}
                  onDrop={() => onDrop(index)}
                  className={cn(
                    'cursor-grab active:cursor-grabbing',
                    dragIndex === index && 'opacity-40',
                  )}
                >
                  <TableCell className="w-8 pr-0 text-muted-foreground">
                    <GripVertical className="h-4 w-4" aria-hidden="true" />
                  </TableCell>
                  <TableCell className="max-w-[240px]">
                    <span className="block truncate font-medium" title={banner.title}>
                      {banner.title}
                    </span>
                    {banner.eyebrow && (
                      <span className="block truncate text-xs text-muted-foreground" title={banner.eyebrow}>
                        {banner.eyebrow}
                      </span>
                    )}
                  </TableCell>
                  <TableCell className="hidden md:table-cell">
                    {banner.imageUrl ? (
                      <ImageWithFallback
                        src={banner.imageUrl}
                        alt={banner.title}
                        className="h-10 w-14 rounded-md border border-border/70 object-cover"
                      />
                    ) : (
                      <span className="text-xs text-muted-foreground">—</span>
                    )}
                  </TableCell>
                  <TableCell>
                    <Badge variant="outline" className="font-mono text-[10px]">
                      {banner.position}
                    </Badge>
                  </TableCell>
                  <TableCell className="hidden lg:table-cell">
                    <span className="flex items-center gap-2 text-xs text-muted-foreground">
                      <span
                        className={`inline-block h-3.5 w-3.5 rounded-full ring-1 ring-border ${bannerToneBg(banner.tone)}`}
                        aria-hidden="true"
                      />
                      {BANNER_TONE_LABELS[banner.tone] ?? banner.tone} ·{' '}
                      {BANNER_LAYOUT_LABELS[bannerLayoutOf(banner)] ?? banner.layout}
                    </span>
                  </TableCell>
                  <TableCell className="hidden sm:table-cell tabular-nums">{banner.sortOrder}</TableCell>
                  <TableCell>
                    <span className={`inline-flex rounded-full px-2 py-0.5 text-[11px] font-semibold ${status.className}`}>
                      {status.label}
                    </span>
                  </TableCell>
                  <TableCell className="hidden xl:table-cell text-right tabular-nums">
                    {(banner.viewCount ?? 0).toLocaleString('vi-VN')}
                  </TableCell>
                  <TableCell className="hidden xl:table-cell text-right tabular-nums">
                    {(banner.clickCount ?? 0).toLocaleString('vi-VN')}
                  </TableCell>
                  <TableCell>
                    <div className="flex justify-end gap-1">
                      <Button variant="ghost" size="icon" aria-label="Sửa" onClick={() => openEdit(banner)}>
                        <Pencil className="h-4 w-4" />
                      </Button>
                      <Button
                        variant="ghost"
                        size="icon"
                        aria-label="Xoá"
                        onClick={() => setPendingDelete(banner)}
                      >
                        <Trash2 className="h-4 w-4 text-destructive" />
                      </Button>
                    </div>
                  </TableCell>
                </TableRow>
              )
            })}
          </TableBody>
        </Table>
      )}

      <Dialog
        open={open}
        onClose={() => setOpen(false)}
        title={editing ? 'Sửa banner' : 'Thêm banner'}
        description="Ảnh chỉ nhận URL (không upload file); link nút bắt đầu bằng '/' hoặc http(s)://. Banner hiển thị theo vị trí và khung thời gian đã đặt."
        className="max-w-2xl"
      >
        <form onSubmit={onSubmit} className="space-y-4" noValidate>
          <Field label="Tiêu đề" htmlFor="banner-title" error={errors.title}>
            <Input
              id="banner-title"
              value={form.title}
              maxLength={200}
              onChange={(event) => setForm((current) => ({ ...current, title: event.target.value }))}
              placeholder="Cuốn sách bán chạy nhất tháng này"
            />
          </Field>

          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Eyebrow (dòng nhỏ phía trên)" htmlFor="banner-eyebrow" error={errors.eyebrow}>
              <Input
                id="banner-eyebrow"
                value={form.eyebrow}
                maxLength={120}
                onChange={(event) => setForm((current) => ({ ...current, eyebrow: event.target.value }))}
                placeholder="ƯU ĐÃI THÁNG 10"
              />
            </Field>
            <Field label="Mô tả" htmlFor="banner-description" error={errors.description}>
              <Textarea
                id="banner-description"
                value={form.description}
                maxLength={500}
                rows={2}
                onChange={(event) =>
                  setForm((current) => ({ ...current, description: event.target.value }))
                }
              />
            </Field>
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Nhãn nút" htmlFor="banner-cta-label" error={errors.ctaLabel}>
              <Input
                id="banner-cta-label"
                value={form.ctaLabel}
                maxLength={80}
                onChange={(event) => setForm((current) => ({ ...current, ctaLabel: event.target.value }))}
                placeholder="Khám phá ngay"
              />
            </Field>
            <Field
              label="Link nút"
              htmlFor="banner-cta-href"
              error={errors.ctaHref}
              hint="Nội bộ: /books?sort=sold_desc — ngoài: https://…"
            >
              <Input
                id="banner-cta-href"
                value={form.ctaHref}
                maxLength={500}
                onChange={(event) => setForm((current) => ({ ...current, ctaHref: event.target.value }))}
                placeholder="/books?sort=sold_desc"
              />
            </Field>
          </div>

          <div className="grid gap-4 sm:grid-cols-3">
            <Field
              label="Vị trí"
              htmlFor="banner-position"
              error={errors.position}
              required
              hint="Trang chủ hiển thị tối đa 2 SIDE và 4 WIDE (theo thứ tự); HERO xoay slider."
            >
              <Select
                id="banner-position"
                value={form.position}
                onChange={(event) => setForm((current) => ({ ...current, position: event.target.value }))}
              >
                {POSITION_OPTIONS.map(([value, label]) => (
                  <option key={value} value={value}>
                    {label}
                  </option>
                ))}
              </Select>
            </Field>
            <Field label="Màu nền" htmlFor="banner-tone" error={errors.tone}>
              <Select
                id="banner-tone"
                value={form.tone}
                onChange={(event) => setForm((current) => ({ ...current, tone: event.target.value }))}
              >
                {TONE_OPTIONS.map(([value, label]) => (
                  <option key={value} value={value}>
                    {label}
                  </option>
                ))}
              </Select>
            </Field>
            <Field
              label="Bố cục"
              htmlFor="banner-layout"
              error={errors.layout}
              hint="Chữ + nút luôn hiển thị nổi trên ảnh; CENTER/IMAGE căn giữa."
            >
              <Select
                id="banner-layout"
                value={form.layout}
                onChange={(event) => setForm((current) => ({ ...current, layout: event.target.value }))}
              >
                {LAYOUT_OPTIONS.map(([value, label]) => (
                  <option key={value} value={value}>
                    {label}
                  </option>
                ))}
              </Select>
            </Field>
          </div>

          {/* Xem trước đúng như storefront: ảnh + lớp phủ tối + chữ/nút nổi trên ảnh */}
          {(() => {
            const centered = form.layout === 'CENTER' || form.layout === 'IMAGE'
            return (
              <div
                className={cn('relative overflow-hidden rounded-xl p-4 text-white', bannerToneBg(form.tone))}
              >
                {form.imageUrl && (
                  <>
                    <ImageWithFallback
                      src={form.imageUrl}
                      alt=""
                      className="absolute inset-0 h-full w-full object-cover"
                    />
                    <div
                      className={cn(
                        'absolute inset-0',
                        centered ? BANNER_SCRIM_CENTER : BANNER_SCRIM_LEFT,
                      )}
                    />
                  </>
                )}
                <div className={cn('relative', centered && 'text-center')}>
                  <p className="text-[10px] font-bold uppercase tracking-widest opacity-80">
                    {form.eyebrow || 'EYEBROW'}
                  </p>
                  <p className="mt-1 text-sm font-bold leading-snug">{form.title || 'Tiêu đề banner'}</p>
                  {form.description && (
                    <p className="mt-1 line-clamp-2 text-xs opacity-90">{form.description}</p>
                  )}
                  {form.ctaLabel && (
                    <span
                      className={cn(
                        'mt-2 inline-block rounded-md bg-white/95 px-2.5 py-1 text-[11px] font-bold text-slate-900 dark:text-slate-100',
                        centered && 'mx-auto',
                      )}
                    >
                      {form.ctaLabel}
                    </span>
                  )}
                </div>
              </div>
            )
          })()}

          <Field
            label="Ảnh URL"
            htmlFor="banner-image"
            error={errors.imageUrl}
            hint="Link ảnh. Tỉ lệ chuẩn bắt buộc: Banner Hero (2.5:1), Side (4:3), Wide (8:1). (Ví dụ: Hero 1200x480px, Wide 1200x150px)"
          >
            <Input
              id="banner-image"
              value={form.imageUrl}
              maxLength={1000}
              onChange={(event) => setForm((current) => ({ ...current, imageUrl: event.target.value }))}
              placeholder="https://…/banner.jpg"
            />
          </Field>
          {form.imageUrl && (
            <ImageWithFallback
              src={form.imageUrl}
              alt="Xem trước ảnh banner"
              className="h-28 w-full rounded-lg border border-border/70 object-cover"
            />
          )}

          <Field
            label="Video URL"
            htmlFor="banner-video"
            error={errors.videoUrl}
            hint="Link video (.mp4, .webm). Ưu tiên phát video thay vì ảnh."
          >
            <Input
              id="banner-video"
              value={form.videoUrl}
              maxLength={1000}
              onChange={(event) => setForm((current) => ({ ...current, videoUrl: event.target.value }))}
              placeholder="https://…/banner.mp4"
            />
          </Field>
          {form.videoUrl && (
            <div className="flex flex-col gap-2">
              <video
                src={form.videoUrl}
                controls
                muted={form.isVideoMuted}
                className="h-28 w-full rounded-lg border border-border/70 object-cover"
              />
              <Checkbox
                id="banner-video-muted"
                checked={form.isVideoMuted}
                onChange={(checked) => setForm((current) => ({ ...current, isVideoMuted: checked }))}
                label="Tắt tiếng video"
                hint="Nên tắt tiếng cho video tự động phát ở trang chủ để không làm phiền khách."
              />
            </div>
          )}

          <div className="grid gap-4 sm:grid-cols-3">
            <Field label="Thứ tự ưu tiên" htmlFor="banner-sort" error={errors.sortOrder} hint="Nhỏ hiện trước">
              <Input
                id="banner-sort"
                type="number"
                value={form.sortOrder}
                onChange={(event) => setForm((current) => ({ ...current, sortOrder: event.target.value }))}
              />
            </Field>
            <Field label="Hiện từ lúc" htmlFor="banner-starts" error={errors.startsAt}>
              <Input
                id="banner-starts"
                type="datetime-local"
                value={form.startsAt}
                onChange={(event) => setForm((current) => ({ ...current, startsAt: event.target.value }))}
              />
            </Field>
            <Field label="Đến lúc" htmlFor="banner-ends" error={errors.endsAt}>
              <Input
                id="banner-ends"
                type="datetime-local"
                value={form.endsAt}
                onChange={(event) => setForm((current) => ({ ...current, endsAt: event.target.value }))}
              />
            </Field>
          </div>

          <Checkbox
            id="banner-active"
            checked={form.active}
            onChange={(checked) => setForm((current) => ({ ...current, active: checked }))}
            label="Đang bật"
            hint="Bật thì banner đủ điều kiện khung giờ mới hiển thị ở trang chủ."
          />

          <div className="flex justify-end gap-2 pt-2">
            <Button type="button" variant="outline" onClick={() => setOpen(false)}>
              Huỷ
            </Button>
            <Button type="submit" loading={save.isPending}>
              Lưu
            </Button>
          </div>
        </form>
      </Dialog>

      <ConfirmDialog
        open={pendingDelete != null}
        title={`Xoá banner “${pendingDelete?.title ?? ''}”?`}
        description="Banner sẽ biến mất khỏi trang chủ ngay lập tức."
        confirmLabel="Xoá"
        destructive
        loading={remove.isPending}
        onConfirm={() => pendingDelete && remove.mutate(pendingDelete.id)}
        onClose={() => setPendingDelete(null)}
      />
    </div>
  )
}
