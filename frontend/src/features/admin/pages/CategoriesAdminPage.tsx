import { useMemo, useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Pencil, Plus, Trash2, Upload } from 'lucide-react'
import { categoriesApi } from '@/api/catalog.ts'
import { errorMessage } from '@/api/client.ts'
import { fieldErrorsFrom } from '@/lib/api-error.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { categorySchema, collectFieldErrors, type FieldErrors } from '@/lib/validation.ts'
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
import { Select } from '@/features/shared/ui/Select.tsx'
import { TableSkeleton } from '@/features/shared/ui/Skeleton.tsx'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/features/shared/ui/Table.tsx'
import { Textarea } from '@/features/shared/ui/Textarea.tsx'
import type { CategoryResponse, ImportColumnSpec } from '@/types/catalog.ts'

interface FormState {
  name: string
  description: string
  parentId: string
}

const EMPTY: FormState = { name: '', description: '', parentId: '' }

/**
 * ID của toàn bộ danh mục cháu (gián tiếp) của `rootId`, không tính chính nó.
 *
 * Chọn cháu làm cha sẽ tạo vòng A → B → C → A. Backend đã chặn và trả 409, nhưng
 * để admin phải bấm "Lưu" mới biết là lãng phí; ở đây loại thẳng khỏi danh sách
 * để lỗi hiện ra ngay lúc chọn. Dùng `visited` phòng khi dữ liệu cũ đã có vòng sẵn
 * thì vòng lặp không dừng.
 */
function descendantIds(all: CategoryResponse[] | undefined, rootId: string | undefined): Set<string> {
  const result = new Set<string>()
  if (!all || !rootId) return result
  const stack = [rootId]
  const visited = new Set<string>([rootId])
  while (stack.length > 0) {
    const currentId = stack.pop() as string
    for (const child of all) {
      if (child.parentId === currentId && !visited.has(child.id)) {
        visited.add(child.id)
        result.add(child.id)
        stack.push(child.id)
      }
    }
  }
  return result
}

/** Cột của file mẫu, khớp thứ tự cột trong `CategoryImporter`. */
const IMPORT_COLUMNS: ImportColumnSpec[] = [
  { key: 'name', label: 'Tên danh mục', required: true, sample: 'Văn học' },
  { key: 'description', label: 'Mô tả', required: false, sample: 'Sách văn học Việt Nam' },
  { key: 'parentName', label: 'Danh mục cha', required: false, sample: 'Sách tổng hợp' },
]

/** Quản trị danh mục (docs/07 §3). */
export function CategoriesAdminPage() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const [editing, setEditing] = useState<CategoryResponse | null>(null)
  const [open, setOpen] = useState(false)
  const [form, setForm] = useState<FormState>(EMPTY)
  const [errors, setErrors] = useState<FieldErrors>({})
  const [pendingDelete, setPendingDelete] = useState<CategoryResponse | null>(null)
  const [importOpen, setImportOpen] = useState(false)

  const categories = useQuery({ queryKey: queryKeys.categories, queryFn: categoriesApi.list })

  // Danh mục không thể chọn làm cha của chính nó, cũng không chọn được cháu của nó.
  const forbiddenParents = useMemo(() => descendantIds(categories.data, editing?.id), [
    categories.data,
    editing?.id,
  ])

  const invalidate = () => void queryClient.invalidateQueries({ queryKey: queryKeys.categories })

  const save = useMutation({
    mutationFn: () =>
      editing
        ? categoriesApi.update(editing.id, {
            name: form.name,
            description: form.description || null,
            parentId: form.parentId || null,
          })
        : categoriesApi.create({
            name: form.name,
            description: form.description || null,
            parentId: form.parentId || null,
          }),
    onSuccess: () => {
      toast.success(editing ? 'Đã cập nhật danh mục' : 'Đã tạo danh mục')
      setOpen(false)
      invalidate()
    },
    onError: (error) => {
      setErrors(fieldErrorsFrom(error))
      toast.error('Không lưu được', errorMessage(error))
    },
  })

  const remove = useMutation({
    mutationFn: (id: string) => categoriesApi.remove(id),
    onSuccess: () => {
      toast.success('Đã xoá danh mục')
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

  const openEdit = (category: CategoryResponse) => {
    setEditing(category)
    setForm({
      name: category.name,
      description: category.description ?? '',
      parentId: category.parentId ?? '',
    })
    setErrors({})
    setOpen(true)
  }

  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    const result = collectFieldErrors(categorySchema, form)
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
        title="Danh mục"
        actions={
          <div className="flex items-center gap-2">
            <ExportCsvButton
              filename={`danh-muc-${new Date().toISOString().slice(0, 10)}.csv`}
              headers={['Tên danh mục', 'Slug', 'Mô tả', 'Danh mục cha']}
              rows={(categories.data ?? []).map((c) => [
                c.name,
                c.slug,
                c.description ?? '',
                categories.data?.find((p) => p.id === c.parentId)?.name ?? '',
              ])}
            />
            <Button variant="outline" onClick={() => setImportOpen(true)}>
              <Upload className="h-4 w-4" /> Nhập từ file
            </Button>
            <Button onClick={openCreate}>
              <Plus className="h-4 w-4" /> Thêm danh mục
            </Button>
          </div>
        }
      />

      {categories.isLoading ? (
        <TableSkeleton />
      ) : categories.isError ? (
        <ErrorState error={categories.error} onRetry={() => categories.refetch()} />
      ) : !categories.data || categories.data.length === 0 ? (
        <EmptyState title="Chưa có danh mục" />
      ) : (
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Tên</TableHead>
              <TableHead className="hidden md:table-cell">Slug</TableHead>
              <TableHead>Mô tả</TableHead>
              <TableHead className="text-right">Thao tác</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {categories.data.map((category) => (
              <TableRow key={category.id}>
                <TableCell className="font-medium">{category.name}</TableCell>
                <TableCell className="hidden text-muted-foreground md:table-cell">{category.slug}</TableCell>
                <TableCell className="max-w-[120px] truncate text-muted-foreground sm:max-w-[320px]">
                  {category.description ?? '—'}
                </TableCell>
                <TableCell>
                  <div className="flex justify-end gap-1">
                    <Button variant="ghost" size="icon" aria-label="Sửa" onClick={() => openEdit(category)}>
                      <Pencil className="h-4 w-4" />
                    </Button>
                    <Button
                      variant="ghost"
                      size="icon"
                      aria-label="Xoá"
                      onClick={() => setPendingDelete(category)}
                    >
                      <Trash2 className="h-4 w-4 text-destructive" />
                    </Button>
                  </div>
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      )}

      <Dialog
        open={open}
        onClose={() => setOpen(false)}
        title={editing ? 'Sửa danh mục' : 'Thêm danh mục'}
      >
        <form onSubmit={onSubmit} className="space-y-4" noValidate>
          <Field label="Tên danh mục" htmlFor="category-name" error={errors.name} required>
            <Input
              id="category-name"
              value={form.name}
              onChange={(event) => setForm((current) => ({ ...current, name: event.target.value }))}
            />
          </Field>
          <Field label="Mô tả" htmlFor="category-description" error={errors.description}>
            <Textarea
              id="category-description"
              value={form.description}
              onChange={(event) =>
                setForm((current) => ({ ...current, description: event.target.value }))
              }
            />
          </Field>
          <Field
            label="Danh mục cha"
            hint={
              editing && forbiddenParents.size > 0
                ? 'Đã ẩn chính danh mục này và các danh mục cháu để tránh tạo vòng.'
                : undefined
            }
          >
            <Select
              value={form.parentId}
              onChange={(event) => setForm((current) => ({ ...current, parentId: event.target.value }))}
            >
              <option value="">— Không có —</option>
              {categories.data
                ?.filter((category) => category.id !== editing?.id && !forbiddenParents.has(category.id))
                .map((category) => (
                  <option key={category.id} value={category.id}>
                    {category.name}
                  </option>
                ))}
            </Select>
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
        title={`Xoá danh mục “${pendingDelete?.name ?? ''}”?`}
        description="Chỉ xoá được khi không còn sách thuộc danh mục."
        confirmLabel="Xoá"
        destructive
        loading={remove.isPending}
        onConfirm={() => pendingDelete && remove.mutate(pendingDelete.id)}
        onClose={() => setPendingDelete(null)}
      />

      <BulkImportDialog
        open={importOpen}
        onClose={() => setImportOpen(false)}
        resource="categories"
        displayName="Danh mục"
        columns={IMPORT_COLUMNS}
        onImported={invalidate}
      />
    </div>
  )
}
