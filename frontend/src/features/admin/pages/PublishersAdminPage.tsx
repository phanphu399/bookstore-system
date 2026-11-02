import { useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Pencil, Plus, Search, Trash2, Upload } from 'lucide-react'
import { publishersApi } from '@/api/catalog.ts'
import { errorMessage } from '@/api/client.ts'
import { fieldErrorsFrom } from '@/lib/api-error.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { collectFieldErrors, publisherSchema, type FieldErrors } from '@/lib/validation.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { Button } from '@/features/shared/ui/Button.tsx'
import { BulkImportDialog } from '@/features/admin/components/BulkImportDialog.tsx'
import { ConfirmDialog } from '@/features/shared/ui/ConfirmDialog.tsx'
import { Dialog } from '@/features/shared/ui/Dialog.tsx'
import { EmptyState } from '@/features/shared/ui/EmptyState.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { ExportCsvButton } from '@/features/shared/ui/ExportCsvButton.tsx'
import { Field } from '@/features/shared/ui/Field.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { PageHeader } from '@/features/shared/ui/PageHeader.tsx'
import { Pagination } from '@/features/shared/ui/Pagination.tsx'
import { TableSkeleton } from '@/features/shared/ui/Skeleton.tsx'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/features/shared/ui/Table.tsx'
import { Textarea } from '@/features/shared/ui/Textarea.tsx'
import type { ImportColumnSpec, PublisherResponse } from '@/types/catalog.ts'

const PAGE_SIZE = 10

interface FormState {
  name: string
  address: string
  website: string
  phone: string
  email: string
  description: string
  country: string
  logoUrl: string
  foundedYear: string
}

const EMPTY: FormState = {
  name: '',
  address: '',
  website: '',
  phone: '',
  email: '',
  description: '',
  country: '',
  logoUrl: '',
  foundedYear: '',
}

/** Gom form thành payload, để chỗ gọi API không lặp lại 10 trường. */
function toPayload(form: FormState) {
  return {
    name: form.name,
    address: form.address || null,
    website: form.website || null,
    phone: form.phone || null,
    email: form.email || null,
    description: form.description || null,
    country: form.country || null,
    logoUrl: form.logoUrl || null,
    foundedYear: form.foundedYear ? Number(form.foundedYear) : null,
  }
}

/** Cột của file mẫu, khớp thứ tự cột trong `PublisherImporter`. */
const IMPORT_COLUMNS: ImportColumnSpec[] = [
  { key: 'name', label: 'Tên NXB', required: true, sample: 'NXB Giáo dục Việt Nam' },
  { key: 'country', label: 'Quốc gia', required: false, sample: 'Việt Nam' },
  { key: 'foundedYear', label: 'Năm thành lập', required: false, sample: '1955' },
  { key: 'website', label: 'Website', required: false, sample: 'https://example.com' },
  { key: 'email', label: 'Email', required: false, sample: 'info@example.com' },
  { key: 'address', label: 'Địa chỉ', required: false, sample: 'Hà Nội' },
  { key: 'phone', label: 'Điện thoại', required: false, sample: '0123456789' },
  { key: 'description', label: 'Mô tả', required: false, sample: 'Nhà xuất bản lớn' },
  { key: 'logoUrl', label: 'Logo', required: false, sample: 'https://example.com/logo.png' },
]

/** Quản trị nhà xuất bản (docs/07 §3). */
export function PublishersAdminPage() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const [page, setPage] = useState(1)
  const [search, setSearch] = useState('')
  const [query, setQuery] = useState('')
  const [editing, setEditing] = useState<PublisherResponse | null>(null)
  const [open, setOpen] = useState(false)
  const [form, setForm] = useState<FormState>(EMPTY)
  const [errors, setErrors] = useState<FieldErrors>({})
  const [pendingDelete, setPendingDelete] = useState<PublisherResponse | null>(null)
  const [importOpen, setImportOpen] = useState(false)

  const params = { query: query || undefined, page, size: PAGE_SIZE }
  const publishers = useQuery({
    queryKey: queryKeys.publishers(params),
    queryFn: () => publishersApi.search(params),
  })

  const invalidate = () => void queryClient.invalidateQueries({ queryKey: ['publishers'] })

  const save = useMutation({
    mutationFn: () => (editing ? publishersApi.update(editing.id, toPayload(form)) : publishersApi.create(toPayload(form))),
    onSuccess: () => {
      toast.success(editing ? 'Đã cập nhật NXB' : 'Đã tạo NXB')
      setOpen(false)
      invalidate()
    },
    onError: (error) => {
      setErrors(fieldErrorsFrom(error))
      toast.error('Không lưu được', errorMessage(error))
    },
  })

  const remove = useMutation({
    mutationFn: (id: string) => publishersApi.remove(id),
    onSuccess: () => {
      toast.success('Đã xoá NXB')
      setPendingDelete(null)
      invalidate()
    },
    onError: (error) => {
      setPendingDelete(null)
      toast.error('Không xoá được', errorMessage(error))
    },
  })

  const openCreate = () => {
    setEditing(null)
    setForm(EMPTY)
    setErrors({})
    setOpen(true)
  }

  const openEdit = (publisher: PublisherResponse) => {
    setEditing(publisher)
    setForm({
      name: publisher.name,
      address: publisher.address ?? '',
      website: publisher.website ?? '',
      phone: publisher.phone ?? '',
      email: publisher.email ?? '',
      description: publisher.description ?? '',
      country: publisher.country ?? '',
      logoUrl: publisher.logoUrl ?? '',
      foundedYear: publisher.foundedYear != null ? String(publisher.foundedYear) : '',
    })
    setErrors({})
    setOpen(true)
  }

  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    const result = collectFieldErrors(publisherSchema, form)
    if (!result.success) {
      setErrors(result.errors)
      return
    }
    setErrors({})
    save.mutate()
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="Nhà xuất bản"
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <Button variant="outline" onClick={() => setImportOpen(true)}>
              <Upload className="h-4 w-4" /> Nhập từ file
            </Button>
            <Button onClick={openCreate}>
              <Plus className="h-4 w-4" /> Thêm NXB
            </Button>
          </div>
        }
      />

      <form
        onSubmit={(event) => {
          event.preventDefault()
          setPage(1)
          setQuery(search)
        }}
        className="flex gap-2"
      >
        <div className="relative flex-1">
          <Search
            className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground"
            aria-hidden="true"
          />
          <Input
            value={search}
            onChange={(event) => setSearch(event.target.value)}
            placeholder="Tìm nhà xuất bản…"
            className="pl-9"
            aria-label="Tìm nhà xuất bản"
          />
        </div>
        <Button type="submit" variant="outline">
          Tìm
        </Button>
        <ExportCsvButton
          filename={`nha-xuat-ban-${new Date().toISOString().slice(0, 10)}.csv`}
          headers={['Tên NXB', 'Quốc gia', 'Năm thành lập', 'Website', 'Email', 'Địa chỉ']}
          rows={(publishers.data?.items ?? []).map((p) => [
            p.name,
            p.country ?? '',
            p.foundedYear != null ? String(p.foundedYear) : '',
            p.website ?? '',
            p.email ?? '',
            p.address ?? '',
          ])}
        />
      </form>

      {publishers.isLoading ? (
        <TableSkeleton />
      ) : publishers.isError ? (
        <ErrorState error={publishers.error} onRetry={() => publishers.refetch()} />
      ) : !publishers.data || publishers.data.items.length === 0 ? (
        <EmptyState title="Không có nhà xuất bản" />
      ) : (
        <div className="space-y-4">
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>Tên</TableHead>
                <TableHead>Quốc gia</TableHead>
                <TableHead>Thành lập</TableHead>
                <TableHead>Website</TableHead>
                <TableHead>Liên hệ</TableHead>
                <TableHead className="text-right">Thao tác</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {publishers.data.items.map((publisher) => (
                <TableRow key={publisher.id}>
                  <TableCell className="font-medium">{publisher.name}</TableCell>
                  <TableCell className="text-muted-foreground">{publisher.country ?? '—'}</TableCell>
                  <TableCell className="whitespace-nowrap text-muted-foreground">
                    {publisher.foundedYear != null ? publisher.foundedYear : '—'}
                  </TableCell>
                  <TableCell className="text-muted-foreground">
                    {publisher.website ? (
                      <a
                        href={publisher.website}
                        target="_blank"
                        rel="noreferrer noopener"
                        className="text-primary underline-offset-4 hover:underline"
                      >
                        {publisher.website}
                      </a>
                    ) : (
                      '—'
                    )}
                  </TableCell>
                  <TableCell className="text-muted-foreground">
                    {publisher.email ?? publisher.phone ?? publisher.address ?? '—'}
                  </TableCell>
                  <TableCell>
                    <div className="flex justify-end gap-1">
                      <Button variant="ghost" size="icon" aria-label="Sửa" onClick={() => openEdit(publisher)}>
                        <Pencil className="h-4 w-4" />
                      </Button>
                      <Button
                        variant="ghost"
                        size="icon"
                        aria-label="Xoá"
                        onClick={() => setPendingDelete(publisher)}
                      >
                        <Trash2 className="h-4 w-4 text-destructive" />
                      </Button>
                    </div>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
          <Pagination
            page={publishers.data.page}
            totalPages={publishers.data.totalPages}
            totalElements={publishers.data.totalElements}
            onPageChange={setPage}
          />
        </div>
      )}

      <Dialog open={open} onClose={() => setOpen(false)} title={editing ? 'Sửa NXB' : 'Thêm NXB'}>
        <form onSubmit={onSubmit} className="space-y-4" noValidate>
          <Field label="Tên NXB" htmlFor="publisher-name" error={errors.name} required>
            <Input
              id="publisher-name"
              value={form.name}
              onChange={(event) => setForm((current) => ({ ...current, name: event.target.value }))}
            />
          </Field>
          <Field label="Địa chỉ" htmlFor="publisher-address" error={errors.address}>
            <Input
              id="publisher-address"
              value={form.address}
              onChange={(event) => setForm((current) => ({ ...current, address: event.target.value }))}
            />
          </Field>
          <Field label="Website" htmlFor="publisher-website" error={errors.website}>
            <Input
              id="publisher-website"
              placeholder="https://..."
              value={form.website}
              onChange={(event) => setForm((current) => ({ ...current, website: event.target.value }))}
            />
          </Field>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Năm thành lập" htmlFor="publisher-founded-year" error={errors.foundedYear}>
              <Input
                id="publisher-founded-year"
                type="number"
                inputMode="numeric"
                min={1000}
                max={2100}
                placeholder="1837"
                value={form.foundedYear}
                onChange={(event) => setForm((current) => ({ ...current, foundedYear: event.target.value }))}
              />
            </Field>
            <Field label="Quốc gia" htmlFor="publisher-country" error={errors.country}>
              <Input
                id="publisher-country"
                value={form.country}
                onChange={(event) => setForm((current) => ({ ...current, country: event.target.value }))}
              />
            </Field>
          </div>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Điện thoại" htmlFor="publisher-phone" error={errors.phone}>
              <Input
                id="publisher-phone"
                type="tel"
                value={form.phone}
                onChange={(event) => setForm((current) => ({ ...current, phone: event.target.value }))}
              />
            </Field>
            <Field label="Email" htmlFor="publisher-email" error={errors.email}>
              <Input
                id="publisher-email"
                type="email"
                value={form.email}
                onChange={(event) => setForm((current) => ({ ...current, email: event.target.value }))}
              />
            </Field>
          </div>
          <Field label="Logo (URL)" htmlFor="publisher-logo" error={errors.logoUrl}>
            <Input
              id="publisher-logo"
              placeholder="https://..."
              value={form.logoUrl}
              onChange={(event) => setForm((current) => ({ ...current, logoUrl: event.target.value }))}
            />
          </Field>
          <Field label="Mô tả" htmlFor="publisher-description" error={errors.description}>
            <Textarea
              id="publisher-description"
              value={form.description}
              onChange={(event) => setForm((current) => ({ ...current, description: event.target.value }))}
            />
          </Field>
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
        title={`Xoá NXB “${pendingDelete?.name ?? ''}”?`}
        confirmLabel="Xoá"
        destructive
        loading={remove.isPending}
onConfirm={() => pendingDelete && remove.mutate(pendingDelete.id)}
        onClose={() => setPendingDelete(null)}
      />

      <BulkImportDialog
        open={importOpen}
        onClose={() => setImportOpen(false)}
        resource="publishers"
        displayName="Nhà xuất bản"
        columns={IMPORT_COLUMNS}
        onImported={() => {
          invalidate()
          setPage(1)
        }}
      />
    </div>
  )
}
