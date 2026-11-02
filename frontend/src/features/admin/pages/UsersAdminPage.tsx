import { useState, useEffect, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  Activity,
  ChevronRight,
  Download,
  ExternalLink,
  Lock,
  LockOpen,
  Mail,
  Pencil,
  Phone,
  Plus,
  RotateCcw,
  Search,
  ShieldAlert,
  ShoppingBag,
  Trash2,
  User,
  X,
} from 'lucide-react'
import { usersApi } from '@/api/users.ts'
import { auditLogsApi } from '@/api/audit.ts'
import { ordersApi } from '@/api/orders.ts'
import { errorMessage } from '@/api/client.ts'
import { downloadCsv } from '@/lib/csv.ts'
import { fieldErrorsFrom } from '@/lib/api-error.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { formatCurrency, formatDate, formatDateTime, formatRelativeTime, isOnline } from '@/lib/format.ts'
import { ROLE_CODES, type UserResponse, type UserStatus } from '@/types/auth.ts'
import { AUDIT_ACTION_LABELS, AUDIT_RESOURCE_LABELS, isGenericAuditAction } from '@/types/audit.ts'
import { adminUserSchema, collectFieldErrors, type FieldErrors } from '@/lib/validation.ts'
import { useAuth } from '@/app/hooks/useAuth.ts'
import { useDebounce } from '@/app/hooks/useDebounce.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { Badge } from '@/features/shared/ui/Badge.tsx'
import { AdminButton } from '@/features/admin/ui/AdminButton.tsx'
import { buttonVariants } from '@/features/shared/ui/button-variants.ts'
import { ConfirmDialog } from '@/features/shared/ui/ConfirmDialog.tsx'
import { Dialog } from '@/features/shared/ui/Dialog.tsx'
import { EmptyState } from '@/features/shared/ui/EmptyState.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { Field } from '@/features/shared/ui/Field.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { PageHeader } from '@/features/shared/ui/PageHeader.tsx'
import { Pagination } from '@/features/shared/ui/Pagination.tsx'
import { Select } from '@/features/shared/ui/Select.tsx'
import { TableSkeleton } from '@/features/shared/ui/Skeleton.tsx'
import { StatusBadge } from '@/features/shared/ui/StatusBadge.tsx'
import { MEMBER_LEVEL_META } from '@/lib/member-level.ts'
import { MemberLevelCard } from '@/features/shared/components/MemberLevelCard.tsx'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/features/shared/ui/Table.tsx'
import { Textarea } from '@/features/shared/ui/Textarea.tsx'
import { UserAvatar } from '@/features/shared/ui/UserAvatar.tsx'
import { UserAuditLogDialog } from '@/features/admin/components/UserAuditLogDialog.tsx'
import { cn } from '@/lib/utils.ts'

const PAGE_SIZE = 10

type UserRoleFilterTab = 'ALL' | 'CUSTOMER' | 'ADMIN' | 'LOCKED'

interface FormState {
  email: string
  fullName: string
  password: string
  phone: string
  roleCode: string
}

const EMPTY: FormState = {
  email: '',
  fullName: '',
  password: '',
  phone: '',
  roleCode: 'CUSTOMER',
}

/**
 * Quản trị người dùng (Admin) — Chuẩn SaaS 2026:
 * - Dải Tab lọc nhanh theo vai trò (Khách hàng / Quản trị viên / Tài khoản bị khoá).
 * - Realtime presence: Đèn xanh báo trạng thái trực tuyến / offline theo mốc thời gian.
 * - Modal xem hồ sơ nhanh (User Detail Drawer/Peek) liên kết trực tiếp tới lịch sử đơn hàng.
 * - Quản lý quyền hạn và lý do khoá tài khoản gửi email tự động.
 */
export function UsersAdminPage() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const { user: currentUser } = useAuth()
  const [page, setPage] = useState(1)
  const [search, setSearch] = useState('')
  const [roleFilterTab, setRoleFilterTab] = useState<UserRoleFilterTab>('ALL')

  const [editing, setEditing] = useState<UserResponse | null>(null)
  const [open, setOpen] = useState(false)
  const [detailUser, setDetailUser] = useState<UserResponse | null>(null)
  const [auditLogOpen, setAuditLogOpen] = useState(false)
  const [form, setForm] = useState<FormState>(EMPTY)
  const [errors, setErrors] = useState<FieldErrors>({})
  const [pendingDelete, setPendingDelete] = useState<UserResponse | null>(null)
  const [lockingUser, setLockingUser] = useState<UserResponse | null>(null)
  const [lockReason, setLockReason] = useState('')
  const [now, setNow] = useState(() => new Date())

  const debouncedSearch = useDebounce(search, 350)

  useEffect(() => {
    const id = window.setInterval(() => setNow(new Date()), 30_000)
    return () => window.clearInterval(id)
  }, [])

  const statusParam: UserStatus | '' = roleFilterTab === 'LOCKED' ? 'LOCKED' : ''
  // Tab vai trò gửi lên server: nếu không thì phân trang chỉ lọc được trang đang xem
  // (mỗi trang 20 người, chọn "Quản trị viên" mà hệ thống có >20 user là mất trắng).
  const roleParam =
    roleFilterTab === 'ALL' || roleFilterTab === 'LOCKED' ? undefined : roleFilterTab

  const params = {
    query: debouncedSearch.trim() || undefined,
    status: statusParam || undefined,
    role: roleParam,
    page,
    size: PAGE_SIZE,
  }

  const users = useQuery({
    queryKey: queryKeys.users(params),
    queryFn: () => usersApi.search(params),
    refetchInterval: 30_000,
  })

  // Xuất CSV lấy theo bộ lọc ở server (tối đa 5.000 dòng) — trước đây xuất từ mảng
  // trên trang nên chỉ tải được đúng 10 dòng admin đang nhìn.
  const exportCsv = useMutation({
    mutationFn: () => usersApi.exportList(params),
    onSuccess: (rows) => {
      downloadCsv(
        `nguoi-dung-${new Date().toISOString().slice(0, 10)}.csv`,
        ['Họ tên', 'Email', 'SĐT', 'Vai trò', 'Trạng thái', 'Ngày tạo'],
        rows.map((u) => [
          u.fullName,
          u.email,
          u.phone ?? '',
          u.roles.join(' | '),
          u.status,
          u.createdAt,
        ]),
      )
    },
    onError: (error) => toast.error('Không xuất được CSV', errorMessage(error)),
  })

  // Lịch sử đơn hàng của người dùng đang xem chi tiết
  const userOrders = useQuery({
    queryKey: ['admin', 'orders', 'user', detailUser?.id],
    queryFn: () => ordersApi.listAll({ userId: detailUser!.id, size: 5 }),
    enabled: Boolean(detailUser?.id),
  })

  // Nhật ký hoạt động của người dùng đang xem (V54) — hiện ngay trong modal hồ sơ
  // để admin thấy khách đã làm gì mà không phải sang trang nhật ký rồi tìm theo email.
  const userAuditLogs = useQuery({
    queryKey: queryKeys.userAuditLogs({ userId: detailUser?.id ?? '', page: 1, size: 8 }),
    queryFn: () =>
      auditLogsApi.forUser({ userId: detailUser!.id, page: 1, size: 8 }),
    enabled: Boolean(detailUser?.id),
  })

  const invalidate = () => {
    void queryClient.invalidateQueries({ queryKey: ['users'] })
    void queryClient.invalidateQueries({ queryKey: ['admin'] })
  }

  const isSelf = (id: string) => currentUser?.id === id

  const save = useMutation({
    mutationFn: () =>
      editing
        ? usersApi.update(editing.id, {
            fullName: form.fullName,
            phone: form.phone || null,
            roleCode: form.roleCode,
          })
        : usersApi.create({
            email: form.email,
            password: form.password,
            fullName: form.fullName,
            phone: form.phone || undefined,
            roleCode: form.roleCode,
          }),
    onSuccess: () => {
      toast.success(editing ? 'Đã cập nhật người dùng' : 'Đã tạo người dùng')
      setOpen(false)
      invalidate()
    },
    onError: (error) => {
      setErrors(fieldErrorsFrom(error))
      toast.error('Không lưu được', errorMessage(error))
    },
  })

  const remove = useMutation({
    mutationFn: (id: string) => usersApi.remove(id),
    onSuccess: () => {
      toast.success('Đã xoá người dùng')
      setPendingDelete(null)
      invalidate()
    },
    onError: (error) => {
      setPendingDelete(null)
      toast.error('Không xoá được', errorMessage(error))
    },
  })

  const unlockUser = useMutation({
    mutationFn: (id: string) => usersApi.unlock(id),
    onSuccess: () => {
      toast.success('Đã mở khoá tài khoản thành công')
      invalidate()
    },
    onError: (error) => toast.error('Không thể mở khoá', errorMessage(error)),
  })

  const lockUser = useMutation({
    mutationFn: ({ id, reason }: { id: string; reason?: string }) => usersApi.lock(id, { reason }),
    onSuccess: () => {
      toast.success('Đã khoá tài khoản người dùng')
      setLockingUser(null)
      setLockReason('')
      invalidate()
    },
    onError: (error) => toast.error('Không thể khoá tài khoản', errorMessage(error)),
  })

  const openCreate = () => {
    setEditing(null)
    setForm(EMPTY)
    setErrors({})
    setOpen(true)
  }

  const openEdit = (user: UserResponse) => {
    setEditing(user)
    setForm({
      email: user.email,
      fullName: user.fullName,
      password: '',
      phone: user.phone ?? '',
      roleCode: user.roles[0] ?? 'CUSTOMER',
    })
    setErrors({})
    setOpen(true)
  }

  const presenceCell = (user: UserResponse) => {
    if (isOnline(user.lastActiveAt, now)) {
      const onlineFor = Math.max(now.getTime() - new Date(user.lastActiveAt!).getTime(), 0) / 60_000
      return (
        <span
          className="inline-flex items-center gap-1.5 text-xs text-emerald-600 font-medium"
          title={`Hoạt động gần nhất: ${formatDateTime(user.lastActiveAt!)}`}
        >
          <span className="h-2 w-2 rounded-full bg-emerald-500 animate-pulse" aria-hidden="true" />
          {onlineFor < 1 ? 'Đang online' : `${Math.floor(onlineFor)}p trước`}
        </span>
      )
    }
    if (!user.lastActiveAt) {
      return (
        <span className="inline-flex items-center text-xs text-muted-foreground" title="Chưa có phiên đăng nhập nào">
          Chưa hoạt động
        </span>
      )
    }
    const rel = formatRelativeTime(user.lastActiveAt, now)
    return (
      <span
        className="inline-flex items-center gap-1.5 text-xs text-muted-foreground"
        title={`Hoạt động gần nhất: ${formatDateTime(user.lastActiveAt)}`}
      >
        <span className="h-1.5 w-1.5 rounded-full bg-slate-400 dark:bg-slate-500" aria-hidden="true" />
        {rel ? `${rel} trước` : 'Vừa hoạt động'}
      </span>
    )
  }

  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    if (editing) {
      if (!form.fullName.trim()) {
        setErrors({ fullName: 'Vui lòng nhập họ tên' })
        return
      }
      setErrors({})
      save.mutate()
      return
    }
    const result = collectFieldErrors(adminUserSchema, form)
    if (!result.success) {
      setErrors(result.errors)
      return
    }
    setErrors({})
    save.mutate()
  }

  const displayedItems = users.data?.items ?? []

  return (
    <div className="space-y-6">

      <PageHeader
        title="Người dùng"
        description="Kiểm soát danh sách tài khoản, phân quyền quản trị và giám sát trạng thái đăng nhập."
        actions={
          <AdminButton onClick={openCreate} className="gap-1.5 shadow-sm rounded-xl">
            <Plus className="h-4 w-4" /> Thêm người dùng
          </AdminButton>
        }
      />

      {/* Dải Tabs vai trò & trạng thái */}
      <div className="flex items-center gap-1.5 overflow-x-auto pb-1 no-scrollbar border-b border-border/60">
        {[
          { label: 'Tất cả tài khoản', value: 'ALL' },
          { label: 'Khách mua hàng (Customer)', value: 'CUSTOMER' },
          { label: 'Quản trị viên (Admin)', value: 'ADMIN' },
          { label: 'Tài khoản đã khoá', value: 'LOCKED' },
        ].map((tab) => {
          const active = roleFilterTab === tab.value
          return (
            <button
              key={tab.value}
              type="button"
              onClick={() => {
                setRoleFilterTab(tab.value as UserRoleFilterTab)
                setPage(1)
              }}
              className={cn(
                'px-3.5 py-2 text-xs sm:text-sm font-medium rounded-xl whitespace-nowrap transition-all duration-200 cursor-pointer',
                active
                  ? 'bg-primary text-primary-foreground font-semibold shadow-xs'
                  : 'text-muted-foreground hover:text-foreground hover:bg-muted/60',
              )}
            >
              {tab.label}
            </button>
          )
        })}
      </div>

      {/* Thanh tìm kiếm */}
      <div className="flex flex-col sm:flex-row flex-wrap items-center gap-2.5">
        <div className="relative flex-1 min-w-[240px] w-full">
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
            placeholder="Tìm theo email, họ tên hoặc số điện thoại…"
            className="pl-9 pr-8 h-10 rounded-xl w-full"
            aria-label="Tìm người dùng"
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

        {(search || roleFilterTab !== 'ALL') && (
          <AdminButton
            variant="ghost"
            size="sm"
            onClick={() => {
              setSearch('')
              setRoleFilterTab('ALL')
              setPage(1)
            }}
            className="h-10 px-2.5 text-xs text-muted-foreground hover:text-foreground rounded-xl"
            title="Đặt lại bộ lọc"
          >
            <RotateCcw className="h-3.5 w-3.5 mr-1" /> Reset
          </AdminButton>
        )}

        <AdminButton
          type="button"
          variant="outline"
          loading={exportCsv.isPending}
          disabled={exportCsv.isPending || users.data?.totalElements === 0}
          onClick={() => exportCsv.mutate()}
          title="Xuất CSV ở server theo đúng bộ lọc đang xem (tối đa 5.000 dòng)"
        >
          {!exportCsv.isPending && <Download className="mr-1.5 h-4 w-4" />}
          Xuất CSV
        </AdminButton>
      </div>

      {/* Danh sách người dùng */}
      {users.isLoading ? (
        <TableSkeleton />
      ) : users.isError ? (
        <ErrorState error={users.error} onRetry={() => users.refetch()} />
      ) : displayedItems.length === 0 ? (
        <EmptyState
          title="Không tìm thấy người dùng nào"
          description="Thử thay đổi từ khoá tìm kiếm hoặc chuyển sang bộ lọc khác."
        />
      ) : (
        <div className="space-y-4">
          {/* Desktop Table View */}
          <div className="hidden md:block rounded-2xl border bg-card overflow-hidden shadow-2xs">
            <Table>
              <TableHeader className="bg-muted/40">
                <TableRow>
                  <TableHead className="font-bold">Người dùng</TableHead>
                  <TableHead className="font-bold">Số điện thoại</TableHead>
                  <TableHead className="font-bold">Vai trò</TableHead>
                  <TableHead className="font-bold">Hạng</TableHead>
                  <TableHead className="font-bold">Hoạt động gần nhất</TableHead>
                  <TableHead className="font-bold">Ngày đăng ký</TableHead>
                  <TableHead className="text-right font-bold min-w-[150px]">Thao tác</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {displayedItems.map((user) => (
                  <TableRow key={user.id} className="hover:bg-muted/30 transition-colors">
                    {/* Avatar & Thông tin */}
                    <TableCell>
                      <button
                        type="button"
                        onClick={() => setDetailUser(user)}
                        className="flex items-center gap-3 text-left hover:opacity-80 transition-opacity cursor-pointer group"
                      >
                        <UserAvatar name={user.fullName} avatarUrl={user.avatarUrl} size="sm" />
                        <div>
                          <p className="font-bold text-sm text-foreground group-hover:text-primary transition-colors flex items-center gap-1.5">
                            {user.fullName}
                            {isSelf(user.id) && (
                              <span className="rounded bg-primary/10 px-1 py-0.2 text-[10px] text-primary font-semibold">
                                Bạn
                              </span>
                            )}
                            {user.status === 'LOCKED' && (
                              <span
                                className="rounded bg-rose-500/10 px-1.5 py-0.5 text-[10px] text-rose-600 font-semibold inline-flex items-center gap-0.5"
                                title={user.lockReason ? `Lý do: ${user.lockReason}` : 'Tài khoản bị khoá'}
                              >
                                <Lock className="h-3 w-3 inline" /> Bị khoá
                              </span>
                            )}
                          </p>
                          <p className="text-xs text-muted-foreground">{user.email}</p>
                        </div>
                      </button>
                    </TableCell>

                    <TableCell className="text-xs text-muted-foreground">
                      {user.phone ? (
                        <a href={`tel:${user.phone}`} className="hover:text-primary transition-colors">
                          {user.phone}
                        </a>
                      ) : (
                        '—'
                      )}
                    </TableCell>

                    {/* Vai trò */}
                    <TableCell>
                      <div className="flex flex-wrap gap-1">
                        {user.roles.map((role) => (
                          <Badge
                            key={role}
                            variant={role === 'ADMIN' ? 'purple' : 'secondary'}
                            className="text-[10px]"
                          >
                            {role}
                          </Badge>
                        ))}
                      </div>
                    </TableCell>

                    {/* Hạng thành viên theo tổng chi tiêu (V59) */}
                    <TableCell>
                      <span
                        className={`inline-flex items-center rounded-full px-2 py-0.5 text-[10px] font-bold ${MEMBER_LEVEL_META[user.memberLevel ?? 'BRONZE'].className}`}
                        title={`Tổng chi tiêu: ${formatCurrency(user.totalSpent ?? 0)}`}
                      >
                        {MEMBER_LEVEL_META[user.memberLevel ?? 'BRONZE'].label}
                      </span>
                    </TableCell>

                    <TableCell>{presenceCell(user)}</TableCell>

                    <TableCell className="text-xs text-muted-foreground">
                      {formatDate(user.createdAt)}
                    </TableCell>

                    {/* Nút hành động */}
                    <TableCell className="text-right">
                      <div className="flex items-center justify-end gap-1">
                        {/* Xem hồ sơ & đơn hàng */}
                        <AdminButton
                          variant="ghost"
                          size="icon"
                          onClick={() => setDetailUser(user)}
                          className="h-8 w-8 rounded-lg"
                          title="Xem thông tin chi tiết"
                        >
                          <User className="h-4 w-4 text-blue-600" />
                        </AdminButton>

                        {/* Khoá / Mở khoá */}
                        {user.status === 'LOCKED' ? (
                          <AdminButton
                            variant="ghost"
                            size="icon"
                            onClick={() => unlockUser.mutate(user.id)}
                            disabled={unlockUser.isPending}
                            className="h-8 w-8 text-emerald-600 rounded-lg hover:bg-emerald-50 dark:hover:bg-emerald-950/40"
                            title="Mở khoá tài khoản"
                          >
                            <LockOpen className="h-4 w-4" />
                          </AdminButton>
                        ) : (
                          <AdminButton
                            variant="ghost"
                            size="icon"
                            disabled={isSelf(user.id)}
                            onClick={() => {
                              setLockingUser(user)
                              setLockReason('')
                            }}
                            className="h-8 w-8 text-amber-600 rounded-lg hover:bg-amber-50 dark:hover:bg-amber-950/40"
                            title="Khoá tài khoản"
                          >
                            <Lock className="h-4 w-4" />
                          </AdminButton>
                        )}

                        <AdminButton
                          variant="ghost"
                          size="icon"
                          onClick={() => openEdit(user)}
                          className="h-8 w-8 rounded-lg"
                          title="Chỉnh sửa thông tin"
                        >
                          <Pencil className="h-4 w-4" />
                        </AdminButton>

                        <AdminButton
                          variant="ghost"
                          size="icon"
                          disabled={isSelf(user.id)}
                          onClick={() => setPendingDelete(user)}
                          className="h-8 w-8 text-destructive rounded-lg hover:bg-destructive/10"
                          title="Xoá tài khoản"
                        >
                          <Trash2 className="h-4 w-4" />
                        </AdminButton>
                      </div>
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </div>

          {/* Mobile Card View */}
          <div className="divide-y rounded-2xl border bg-card md:hidden overflow-hidden shadow-2xs">
            {displayedItems.map((user) => (
              <div key={user.id} className="p-4 space-y-3">
                <div className="flex items-center justify-between gap-2">
                  <div className="flex items-center gap-2.5 min-w-0">
                    <UserAvatar name={user.fullName} size="sm" />
                    <div className="min-w-0">
                      <p className="font-bold text-sm text-foreground truncate flex items-center gap-1.5">
                        {user.fullName}
                        {isSelf(user.id) && (
                          <span className="rounded bg-primary/10 px-1 py-0.2 text-[10px] text-primary font-semibold shrink-0">
                            Bạn
                          </span>
                        )}
                      </p>
                      <p className="text-xs text-muted-foreground truncate">{user.email}</p>
                    </div>
                  </div>
                  {user.status === 'LOCKED' && (
                    <Badge variant="destructive" className="shrink-0 text-[10px] gap-1">
                      <Lock className="h-3 w-3" /> Bị khoá
                    </Badge>
                  )}
                </div>

                <div className="flex items-center justify-between text-xs text-muted-foreground">
                  <span>Vai trò: <strong className="text-foreground">{user.roles.join(', ')}</strong></span>
                  <span>{presenceCell(user)}</span>
                </div>

                <div className="flex items-center gap-2 text-xs">
                  <span
                    className={`inline-flex items-center rounded-full px-2 py-0.5 text-[10px] font-bold ${MEMBER_LEVEL_META[user.memberLevel ?? 'BRONZE'].className}`}
                  >
                    {MEMBER_LEVEL_META[user.memberLevel ?? 'BRONZE'].label}
                  </span>
                  <span className="text-muted-foreground">Tích luỹ {formatCurrency(user.totalSpent ?? 0)}</span>
                </div>

                <div className="flex items-center justify-between pt-2 border-t border-border/50 text-xs">
                  <span className="text-muted-foreground">Đăng ký: {formatDate(user.createdAt)}</span>
                  <div className="flex items-center gap-1">
                    <AdminButton
                      variant="ghost"
                      size="sm"
                      className="h-7 px-2"
                      onClick={() => setDetailUser(user)}
                    >
                      Hồ sơ
                    </AdminButton>
                    <AdminButton
                      variant="ghost"
                      size="sm"
                      className="h-7 px-2"
                      onClick={() => openEdit(user)}
                    >
                      Sửa
                    </AdminButton>
                  </div>
                </div>
              </div>
            ))}
          </div>

          {users.data && (
            <Pagination
              page={users.data.page}
              totalPages={users.data.totalPages}
              totalElements={users.data.totalElements}
              onPageChange={setPage}
            />
          )}
        </div>
      )}

      {/* Modal Xem Hồ Sơ Chi Tiết & Lịch Sử (Side Peek Panel) */}
      <Dialog
        open={Boolean(detailUser)}
        onClose={() => setDetailUser(null)}
        title="Thông tin chi tiết người dùng"
      >
        {detailUser && (
          <div className="space-y-4 pt-1">
            <div className="flex items-center gap-3.5 rounded-2xl bg-muted/30 p-4 border border-border/60">
              <UserAvatar name={detailUser.fullName} size="lg" />
              <div className="min-w-0 flex-1 space-y-0.5">
                <h4 className="font-bold text-base text-foreground flex items-center gap-2">
                  {detailUser.fullName}
                  {isSelf(detailUser.id) && (
                    <span className="rounded bg-primary/10 px-1.5 py-0.5 text-[10px] text-primary font-semibold">
                      Tài khoản của bạn
                    </span>
                  )}
                </h4>
                <p className="text-xs text-muted-foreground flex items-center gap-1.5">
                  <Mail className="h-3.5 w-3.5 text-primary" /> {detailUser.email}
                </p>
                {detailUser.phone && (
                  <p className="text-xs text-muted-foreground flex items-center gap-1.5">
                    <Phone className="h-3.5 w-3.5 text-primary" /> {detailUser.phone}
                  </p>
                )}
              </div>
            </div>

            <div className="grid grid-cols-2 gap-3 text-xs">
              <div className="rounded-xl border border-border/70 p-3 space-y-1">
                <span className="text-[11px] text-muted-foreground block">Trạng thái tài khoản</span>
                <div className="flex items-center gap-1.5 pt-0.5">
                  <StatusBadge status={detailUser.status} type="user" />
                </div>
              </div>

              <div className="rounded-xl border border-border/70 p-3 space-y-1">
                <span className="text-[11px] text-muted-foreground block">Hoạt động gần nhất</span>
                <div className="pt-0.5">{presenceCell(detailUser)}</div>
              </div>
            </div>

            {detailUser.status === 'LOCKED' && detailUser.lockReason && (
              <div className="rounded-xl border border-rose-500/30 bg-rose-500/10 p-3 text-xs text-rose-700 dark:text-rose-400">
                <span className="font-bold block">Lý do bị khoá:</span>
                <p className="mt-0.5">{detailUser.lockReason}</p>
              </div>
            )}

            <MemberLevelCard
              level={detailUser.memberLevel}
              totalSpent={detailUser.totalSpent}
              nextLevel={detailUser.nextMemberLevel}
              nextThreshold={detailUser.nextLevelThreshold}
            />

            {/* Lịch sử đơn hàng của khách */}
            <div className="space-y-2.5 pt-2 border-t border-border/60">
              <div className="flex items-center justify-between">
                <span className="text-xs font-bold text-foreground flex items-center gap-1.5">
                  <ShoppingBag className="h-3.5 w-3.5 text-primary" />
                  Đơn hàng gần đây ({userOrders.data?.totalElements ?? 0})
                </span>
                {userOrders.data && userOrders.data.totalElements > 0 && (
                  <span className="text-[11px] text-muted-foreground">
                    Tổng chi tiêu:{' '}
                    <strong className="text-primary font-semibold">
                      {formatCurrency(
                        userOrders.data.items.reduce((acc, o) => acc + Number(o.totalAmount || 0), 0),
                      )}
                    </strong>
                  </span>
                )}
              </div>

              {userOrders.isLoading ? (
                <div className="space-y-2 py-2">
                  <div className="h-10 w-full animate-pulse rounded-xl bg-muted/60" />
                  <div className="h-10 w-full animate-pulse rounded-xl bg-muted/60" />
                </div>
              ) : !userOrders.data || userOrders.data.items.length === 0 ? (
                <div className="rounded-xl border border-dashed border-border/80 p-4 text-center">
                  <p className="text-xs text-muted-foreground">Khách hàng chưa có đơn hàng nào trong hệ thống.</p>
                </div>
              ) : (
                <div className="space-y-1.5 max-h-56 overflow-y-auto pr-0.5">
                  {userOrders.data.items.map((order) => (
                    <div
                      key={order.id}
                      className="flex items-center justify-between gap-2 rounded-xl border border-border/60 bg-muted/20 p-2.5 text-xs hover:bg-muted/40 transition-colors"
                    >
                      <div className="min-w-0 flex-1 space-y-0.5">
                        <div className="flex items-center gap-2">
                          <span className="font-mono font-bold text-foreground">{order.orderNumber}</span>
                          <StatusBadge status={order.status} />
                        </div>
                        <p className="text-[11px] text-muted-foreground">
                          {formatDateTime(order.createdAt)} · {order.items?.length ?? 0} quyển sách
                        </p>
                      </div>
                      <div className="text-right shrink-0 flex items-center gap-2">
                        <span className="font-bold text-primary">{formatCurrency(order.totalAmount)}</span>
                        <Link
                          to={`/admin/orders/${order.id}`}
                          className={cn(
                            buttonVariants({ variant: 'ghost', size: 'sm' }),
                            'h-7 w-7 p-0 text-muted-foreground hover:text-primary rounded-lg',
                          )}
                          title="Xem chi tiết đơn"
                        >
                          <ExternalLink className="h-3.5 w-3.5" />
                        </Link>
                      </div>
                    </div>
                  ))}
                </div>
              )}

              {/* Nhật ký hoạt động của người dùng (V54) */}
              <div className="space-y-2.5 pt-2 border-t border-border/60">
                <div className="flex items-center justify-between">
                  <span className="text-xs font-bold text-foreground flex items-center gap-1.5">
                    <Activity className="h-3.5 w-3.5 text-primary" />
                    Nhật ký hoạt động ({userAuditLogs.data?.totalElements ?? 0})
                  </span>
                  {userAuditLogs.data && userAuditLogs.data.totalElements > 0 && (
                    <span className="text-[11px] text-muted-foreground">8 thao tác gần nhất</span>
                  )}
                </div>

                {userAuditLogs.isLoading ? (
                  <div className="space-y-2 py-2">
                    <div className="h-10 w-full animate-pulse rounded-xl bg-muted/60" />
                    <div className="h-10 w-full animate-pulse rounded-xl bg-muted/60" />
                  </div>
                ) : userAuditLogs.isError ? (
                  <div className="rounded-xl border border-border/80 p-3 text-xs text-muted-foreground">
                    Không tải được nhật ký hoạt động.
                  </div>
                ) : !userAuditLogs.data || userAuditLogs.data.items.length === 0 ? (
                  <div className="rounded-xl border border-dashed border-border/80 p-4 text-center">
                    <p className="text-xs text-muted-foreground">
                      Chưa có thao tác nào được ghi nhận cho tài khoản này.
                    </p>
                  </div>
                ) : (
                  <div className="space-y-1.5 max-h-60 overflow-y-auto pr-0.5">
                    {userAuditLogs.data.items.map((log) => (
                      <div
                        key={log.id}
                        className="flex items-start justify-between gap-2 rounded-xl border border-border/60 bg-muted/20 p-2.5 text-xs"
                      >
                        <div className="min-w-0 flex-1 space-y-0.5">
                          <div className="flex flex-wrap items-center gap-1.5">
                            {/* Hành động ghi log tự động (REQUEST, ACCESS) không có tiêu
                                đề tiếng Việt: nhãn "Cửa hàng"/"Truy cập cửa hàng" chỉ chỉ
                                tên tài nguyên, đọc lên tưởng admin vừa thao tác. */}
                            {isGenericAuditAction(log.action) ? (
                              <span className="font-mono text-[10px] font-semibold text-sky-700 dark:text-sky-400">
                                {log.method ? `${log.method} ${log.path ?? ''}` : 'Yêu cầu tự động'}
                              </span>
                            ) : (
                              <span className="font-semibold text-foreground">
                                {log.actionLabel ?? AUDIT_ACTION_LABELS[log.action] ?? log.action}
                              </span>
                            )}
                            {log.resource && (
                              <span className="rounded bg-muted px-1.5 py-0.5 text-[10px] text-muted-foreground">
                                {AUDIT_RESOURCE_LABELS[log.resource] ?? log.resource}
                              </span>
                            )}
                            {log.status === 'FAILED' && (
                              <Badge variant="destructive">
                                <ShieldAlert className="h-3 w-3" /> Thất bại
                              </Badge>
                            )}
                          </div>
                          <p className="text-[11px] text-muted-foreground break-words">
                            {log.description ?? log.path ?? '—'}
                          </p>
                        </div>
                        <div className="text-right shrink-0 space-y-0.5">
                          <p className="text-[11px] text-muted-foreground whitespace-nowrap">
                            {formatDateTime(log.createdAt)}
                          </p>
                          {log.ip && (
                            <p className="font-mono text-[10px] text-muted-foreground">{log.ip}</p>
                          )}
                        </div>
                      </div>
                    ))}
                  </div>
                )}

                <button
                  type="button"
                  onClick={() => setAuditLogOpen(true)}
                  className={cn(
                    buttonVariants({ variant: 'outline', size: 'sm' }),
                    'w-full justify-between rounded-xl h-10 border-border/80 text-xs font-semibold hover:border-primary/50',
                  )}
                >
                  <span className="flex items-center gap-2">
                    <Activity className="h-4 w-4 text-primary" />
                    Xem nhật ký trong hộp thoại
                  </span>
                  <span className="flex items-center gap-1 text-[11px] text-primary">
                    <span>Lọc &amp; xem chi tiết</span>
                    <ChevronRight className="h-3.5 w-3.5" />
                  </span>
                </button>
                <Link
                  to={`/admin/audit-logs?query=${encodeURIComponent(detailUser.email ?? '')}`}
                  className="flex items-center justify-center gap-1.5 text-[11px] text-muted-foreground underline-offset-2 hover:text-primary hover:underline"
                >
                  Mở trang nhật ký đầy đủ (tra cứu toàn hệ thống, xuất CSV)
                  <ExternalLink className="h-3 w-3" />
                </Link>
              </div>

              {/* Nút xem toàn bộ đơn trên trang Quản lý đơn */}
              <Link
                to={`/admin/orders?userId=${detailUser.id}&customerName=${encodeURIComponent(detailUser.fullName)}`}
                className={cn(
                  buttonVariants({ variant: 'outline', size: 'sm' }),
                  'w-full justify-between rounded-xl h-10 border-border/80 text-xs font-semibold hover:border-primary/50',
                )}
              >
                <span className="flex items-center gap-2">
                  <ShoppingBag className="h-4 w-4 text-primary" />
                  Xem tất cả đơn hàng trên trang Quản lý đơn
                </span>
                <div className="flex items-center gap-1 text-[11px] text-primary">
                  <span>Mở danh sách</span>
                  <ExternalLink className="h-3.5 w-3.5" />
                </div>
              </Link>
            </div>
          </div>
        )}
      </Dialog>

      {/* Modal Thêm / Sửa người dùng */}
      <Dialog
        open={open}
        onClose={() => setOpen(false)}
        title={editing ? 'Sửa thông tin người dùng' : 'Thêm người dùng mới'}
      >
        <form onSubmit={onSubmit} className="space-y-4" noValidate>
          <Field label="Email đăng nhập" htmlFor="user-email" error={errors.email} required>
            <Input
              id="user-email"
              type="email"
              value={form.email}
              disabled={Boolean(editing)}
              onChange={(event) => setForm((current) => ({ ...current, email: event.target.value }))}
              className="h-10 rounded-xl"
            />
          </Field>
          {!editing && (
            <Field
              label="Mật khẩu ban đầu"
              htmlFor="user-password"
              error={errors.password}
              hint="Tối thiểu 8 ký tự, gồm chữ hoa, chữ thường và chữ số"
              required
            >
              <Input
                id="user-password"
                type="password"
                value={form.password}
                onChange={(event) => setForm((current) => ({ ...current, password: event.target.value }))}
                className="h-10 rounded-xl"
              />
            </Field>
          )}
          <Field label="Họ và tên" htmlFor="user-fullName" error={errors.fullName} required>
            <Input
              id="user-fullName"
              value={form.fullName}
              onChange={(event) => setForm((current) => ({ ...current, fullName: event.target.value }))}
              className="h-10 rounded-xl"
            />
          </Field>
          <Field label="Số điện thoại" htmlFor="user-phone" error={errors.phone}>
            <Input
              id="user-phone"
              value={form.phone}
              onChange={(event) => setForm((current) => ({ ...current, phone: event.target.value }))}
              className="h-10 rounded-xl"
            />
          </Field>
          <Field label="Vai trò hệ thống" required>
            <Select
              value={form.roleCode}
              disabled={Boolean(editing && isSelf(editing.id) && form.roleCode === 'ADMIN')}
              onChange={(event) => setForm((current) => ({ ...current, roleCode: event.target.value }))}
              className="h-10 rounded-xl"
            >
              {ROLE_CODES.map((role) => (
                <option key={role} value={role}>
                  {role}
                </option>
              ))}
            </Select>
          </Field>
          <div className="flex justify-end gap-2 pt-3 border-t">
            <AdminButton variant="ghost" onClick={() => setOpen(false)} className="rounded-xl">
              Huỷ
            </AdminButton>
            <AdminButton type="submit" loading={save.isPending} className="rounded-xl font-semibold px-4">
              Lưu thay đổi
            </AdminButton>
          </div>
        </form>
      </Dialog>

      {/* Xác nhận xoá */}
      <ConfirmDialog
        open={pendingDelete != null}
        title={`Xoá người dùng “${pendingDelete?.fullName ?? ''}”?`}
        description="Tài khoản sẽ bị xoá vĩnh viễn, không thể khôi phục. Đơn hàng đã đặt vẫn được lưu (không gắn người mua); đánh giá, giỏ hàng, yêu thích và mã đã lưu của tài khoản này sẽ bị xoá theo."
        confirmLabel="Xác nhận xoá"
        destructive
        loading={remove.isPending}
        onConfirm={() => pendingDelete && remove.mutate(pendingDelete.id)}
        onClose={() => setPendingDelete(null)}
      />

      {/* Modal Khoá tài khoản có lý do */}
      <Dialog
        open={Boolean(lockingUser)}
        onClose={() => setLockingUser(null)}
        title={`Khoá tài khoản “${lockingUser?.fullName ?? ''}”?`}
      >
        <div className="space-y-4">
          <p className="text-sm text-muted-foreground">
            Người dùng sẽ không thể đăng nhập. Một email thông báo (kèm lý do) sẽ được gửi tới{' '}
            <span className="font-semibold text-foreground">{lockingUser?.email ?? ''}</span>.
          </p>
          <Field label="Lý do khoá (tuỳ chọn)" htmlFor="lock-reason" hint="Tối đa 500 ký tự">
            <Textarea
              id="lock-reason"
              value={lockReason}
              onChange={(event) => setLockReason(event.target.value)}
              placeholder="Ví dụ: Vi phạm chính sách khi có hành vi gian lận, spam, nội dung độc hại…"
              maxLength={500}
              rows={3}
              className="rounded-xl"
            />
          </Field>
        </div>
        <footer className="mt-4 flex justify-end gap-2 pt-2 border-t">
          <AdminButton variant="ghost" onClick={() => setLockingUser(null)} className="rounded-xl">
            Huỷ
          </AdminButton>
          <AdminButton
            variant="destructive"
            loading={lockUser.isPending}
            onClick={() => lockingUser && lockUser.mutate({ id: lockingUser.id, reason: lockReason.trim() })}
            className="rounded-xl font-semibold"
          >
            Khoá tài khoản
          </AdminButton>
        </footer>
      </Dialog>

      {/* Hộp thoại nhật ký hoạt động — mở từ modal hồ sơ ở trên, lồng nhau nên ESC chỉ
          đóng tầng trên cùng (Dialog tự tính chiều sâu ngăn xếp). */}
      <UserAuditLogDialog
        open={auditLogOpen}
        onClose={() => setAuditLogOpen(false)}
        user={
          detailUser
            ? { id: detailUser.id, fullName: detailUser.fullName, email: detailUser.email }
            : null
        }
      />
    </div>
  )
}
