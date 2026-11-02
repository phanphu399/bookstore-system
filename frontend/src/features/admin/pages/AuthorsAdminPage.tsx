import { useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Pencil, Plus, Search, Trash2, Upload } from 'lucide-react'
import { authorsApi } from '@/api/catalog.ts'
import { errorMessage } from '@/api/client.ts'
import { fieldErrorsFrom } from '@/lib/api-error.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { authorSchema, collectFieldErrors, type FieldErrors } from '@/lib/validation.ts'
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
import type { AuthorResponse, ImportColumnSpec } from '@/types/catalog.ts'

const PAGE_SIZE = 10

interface FormState {
  name: string
  bio: string
  country: string
  birthYear: string
  deathYear: string
  photoUrl: string
  website: string
}

const EMPTY: FormState = {
  name: '',
  bio: '',
  country: '',
  birthYear: '',
  deathYear: '',
  photoUrl: '',
  website: '',
}

/** Gom form thành payload, để chỗ gọi API không lặp lại 8 trường. */
function toPayload(form: FormState) {
  return {
    name: form.name,
    bio: form.bio || null,
    country: form.country || null,
    birthYear: form.birthYear ? Number(form.birthYear) : null,
    deathYear: form.deathYear ? Number(form.deathYear) : null,
    photoUrl: form.photoUrl || null,
    website: form.website || null,
  }
}

/** Cột của file mẫu, khớp thứ tự cột trong `AuthorImporter`. */
const IMPORT_COLUMNS: ImportColumnSpec[] = [
  { key: 'name', label: 'Tên tác giả', required: true, sample: 'Nguyễn Du' },
  { key: 'country', label: 'Quốc gia', required: false, sample: 'Việt Nam' },
  { key: 'birthYear', label: 'Năm sinh', required: false, sample: '1820' },
  { key: 'deathYear', label: 'Năm mất', required: false, sample: '1900' },
  { key: 'website', label: 'Website', required: false, sample: 'https://example.com' },
  { key: 'bio', label: 'Tiểu sử', required: false, sample: 'Nhà văn lập hiện' },
  { key: 'photoUrl', label: 'Ảnh', required: false, sample: 'https://example.com/anh.jpg' },
]

/** Quản trị tác giả (docs/07 §3). */
export function AuthorsAdminPage() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const [page, setPage] = useState(1)
  const [search, setSearch] = useState('')
  const [query, setQuery] = useState('')
  const [editing, setEditing] = useState<AuthorResponse | null>(null)
  const [open, setOpen] = useState(false)
  const [form, setForm] = useState<FormState>(EMPTY)
  const [errors, setErrors] = useState<FieldErrors>({})
  const [pendingDelete, setPendingDelete] = useState<AuthorResponse | null>(null)
  const [importOpen, setImportOpen] = useState(false)

  const params = { query: query || undefined, page, size: PAGE_SIZE }
  const authors = useQuery({
    queryKey: queryKeys.authors(params),
    queryFn: () => authorsApi.search(params),
  })

  const invalidate = () => void queryClient.invalidateQueries({ queryKey: ['authors'] })

  const save = useMutation({
    mutationFn: () => (editing ? authorsApi.update(editing.id, toPayload(form)) : authorsApi.create(toPayload(form))),
    onSuccess: () => {
      toast.success(editing ? 'Đã cập nhật tác giả' : 'Đã tạo tác giả')
      setOpen(false)
      invalidate()
    },
    onError: (error) => {
      setErrors(fieldErrorsFrom(error))
      toast.error('Không lưu được', errorMessage(error))
    },
  })

  const remove = useMutation({
    mutationFn: (id: string) => authorsApi.remove(id),
    onSuccess: () => {
      toast.success('Đã xoá tác giả')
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

  const openEdit = (author: AuthorResponse) => {
    setEditing(author)
    setForm({
      name: author.name,
      bio: author.bio ?? '',
      country: author.country ?? '',
      birthYear: author.birthYear != null ? String(author.birthYear) : '',
      deathYear: author.deathYear != null ? String(author.deathYear) : '',
      photoUrl: author.photoUrl ?? '',
      website: author.website ?? '',
    })
    setErrors({})
    setOpen(true)
  }

  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    const result = collectFieldErrors(authorSchema, form)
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
        title="Tác giả"
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <Button variant="outline" onClick={() => setImportOpen(true)}>
              <Upload className="h-4 w-4" /> Nhập từ file
            </Button>
            <Button onClick={openCreate}>
              <Plus className="h-4 w-4" /> Thêm tác giả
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
            placeholder="Tìm tác giả…"
            className="pl-9"
            aria-label="Tìm tác giả"
          />
        </div>
        <Button type="submit" variant="outline">
          Tìm
        </Button>
        <ExportCsvButton
          filename={`tac-gia-${new Date().toISOString().slice(0, 10)}.csv`}
          headers={['Tên tác giả', 'Quốc gia', 'Năm sinh', 'Năm mất', 'Website', 'Tiểu sử']}
          rows={(authors.data?.items ?? []).map((a) => [
            a.name,
            a.country ?? '',
            a.birthYear != null ? String(a.birthYear) : '',
            a.deathYear != null ? String(a.deathYear) : '',
            a.website ?? '',
            a.bio ?? '',
          ])}
        />
      </form>

      {authors.isLoading ? (
        <TableSkeleton />
      ) : authors.isError ? (
        <ErrorState error={authors.error} onRetry={() => authors.refetch()} />
      ) : !authors.data || authors.data.items.length === 0 ? (
        <EmptyState title="Không có tác giả" />
      ) : (
        <div className="space-y-4">
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>Tên</TableHead>
                <TableHead>Quốc gia</TableHead>
                <TableHead>Năm</TableHead>
                <TableHead>Tiểu sử</TableHead>
                <TableHead className="text-right">Thao tác</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {authors.data.items.map((author) => (
                <TableRow key={author.id}>
                  <TableCell className="font-medium">{author.name}</TableCell>
                  <TableCell className="text-muted-foreground">{author.country ?? '—'}</TableCell>
                  <TableCell className="whitespace-nowrap text-muted-foreground">
                    {author.birthYear != null
                      ? author.deathYear != null
                        ? `${author.birthYear}–${author.deathYear}`
                        : `${author.birthYear}–nay`
                      : '—'}
                  </TableCell>
                  <TableCell className="max-w-[360px] truncate text-muted-foreground">
                    {author.bio ?? '—'}
                  </TableCell>
                  <TableCell>
                    <div className="flex justify-end gap-1">
                      <Button variant="ghost" size="icon" aria-label="Sửa" onClick={() => openEdit(author)}>
                        <Pencil className="h-4 w-4" />
                      </Button>
                      <Button variant="ghost" size="icon" aria-label="Xoá" onClick={() => setPendingDelete(author)}>
                        <Trash2 className="h-4 w-4 text-destructive" />
                      </Button>
                    </div>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
          <Pagination
            page={authors.data.page}
            totalPages={authors.data.totalPages}
            totalElements={authors.data.totalElements}
            onPageChange={setPage}
          />
        </div>
      )}

      <Dialog open={open} onClose={() => setOpen(false)} title={editing ? 'Sửa tác giả' : 'Thêm tác giả'}>
        <form onSubmit={onSubmit} className="space-y-4" noValidate>
          <Field label="Tên tác giả" htmlFor="author-name" error={errors.name} required>
            <Input
              id="author-name"
              value={form.name}
              onChange={(event) => setForm((current) => ({ ...current, name: event.target.value }))}
            />
          </Field>
          <Field label="Quốc gia" htmlFor="author-country" error={errors.country}>
            <Input
              id="author-country"
              value={form.country}
              onChange={(event) => setForm((current) => ({ ...current, country: event.target.value }))}
            />
          </Field>
          <Field label="Tiểu sử" htmlFor="author-bio" error={errors.bio}>
            <Textarea
              id="author-bio"
              value={form.bio}
              onChange={(event) => setForm((current) => ({ ...current, bio: event.target.value }))}
            />
          </Field>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Năm sinh" htmlFor="author-birth-year" error={errors.birthYear}>
              <Input
                id="author-birth-year"
                type="number"
                inputMode="numeric"
                min={1000}
                max={2100}
                placeholder="1975"
                value={form.birthYear}
                onChange={(event) => setForm((current) => ({ ...current, birthYear: event.target.value }))}
              />
            </Field>
            <Field label="Năm mất" htmlFor="author-death-year" error={errors.deathYear}>
              <Input
                id="author-death-year"
                type="number"
                inputMode="numeric"
                min={1000}
                max={2100}
                placeholder="2020"
                value={form.deathYear}
                onChange={(event) => setForm((current) => ({ ...current, deathYear: event.target.value }))}
              />
            </Field>
          </div>
          <Field label="Ảnh tác giả (URL)" htmlFor="author-photo" error={errors.photoUrl}>
            <Input
              id="author-photo"
              placeholder="https://..."
              value={form.photoUrl}
              onChange={(event) => setForm((current) => ({ ...current, photoUrl: event.target.value }))}
            />
          </Field>
          <Field label="Website" htmlFor="author-website" error={errors.website}>
            <Input
              id="author-website"
              placeholder="https://..."
              value={form.website}
              onChange={(event) => setForm((current) => ({ ...current, website: event.target.value }))}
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
        title={`Xoá tác giả “${pendingDelete?.name ?? ''}”?`}
        confirmLabel="Xoá"
        destructive
        loading={remove.isPending}
        onConfirm={() => pendingDelete && remove.mutate(pendingDelete.id)}
        onClose={() => setPendingDelete(null)}
      />

      <BulkImportDialog
        open={importOpen}
        onClose={() => setImportOpen(false)}
        resource="authors"
        displayName="Tác giả"
        columns={IMPORT_COLUMNS}
        onImported={() => {
          invalidate()
          setPage(1)
        }}
      />
    </div>
  )
}
