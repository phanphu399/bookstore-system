import { useMemo, useRef, useState, type ChangeEvent, type FormEvent } from 'react'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  Activity,
  Database,
  Eye,
  FileText,
  RefreshCw,
  RotateCw,
  Search,
  ThumbsDown,
  ThumbsUp,
  Trash2,
  Upload,
} from 'lucide-react'
import { errorMessage } from '@/api/client.ts'
import { aiAdminApi } from '@/api/ai-admin.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { formatDateTime, formatNumber, formatRelativeTime } from '@/lib/format.ts'
import { cn } from '@/lib/utils.ts'
import type { AiSettingItem } from '@/types/ai-admin.ts'
import type { AiMessageView } from '@/types/ai.ts'
import { Badge } from '@/features/shared/ui/Badge.tsx'
import { Button } from '@/features/shared/ui/Button.tsx'
import { Card, CardContent, CardHeader, CardTitle } from '@/features/shared/ui/Card.tsx'
import { ConfirmDialog } from '@/features/shared/ui/ConfirmDialog.tsx'
import { Dialog } from '@/features/shared/ui/Dialog.tsx'
import { EmptyState } from '@/features/shared/ui/EmptyState.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { PageHeader } from '@/features/shared/ui/PageHeader.tsx'
import { Pagination } from '@/features/shared/ui/Pagination.tsx'
import { Select } from '@/features/shared/ui/Select.tsx'
import { TableSkeleton } from '@/features/shared/ui/Skeleton.tsx'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/features/shared/ui/Table.tsx'
import { Textarea } from '@/features/shared/ui/Textarea.tsx'
import { useToast } from '@/app/hooks/useToast.ts'

const PAGE_SIZE = 10

const TABS = [
  { key: 'conversations', label: 'Hội thoại', icon: Activity },
  { key: 'prompts', label: 'Prompt', icon: FileText },
  { key: 'documents', label: 'Tài liệu', icon: Database },
] as const

type TabKey = (typeof TABS)[number]['key']

const KINDS = ['ADVISOR', 'RAG', 'SEARCH', 'EXPLAIN'] as const

function statusVariant(status: string): 'success' | 'info' | 'warning' | 'destructive' | 'secondary' {
  switch (status) {
    case 'COMPLETED':
      return 'success'
    case 'PROCESSING':
      return 'info'
    case 'PENDING':
      return 'warning'
    case 'FAILED':
      return 'destructive'
    default:
      return 'secondary'
  }
}

/** Thẻ số liệu nhỏ trong các lưới tổng quan. */
function Stat({ label, value, hint }: { label: string; value: string; hint?: string }) {
  return (
    <div className="rounded-md border bg-muted/30 px-3 py-2">
      <p className="text-xs text-muted-foreground">{label}</p>
      <p className="text-lg font-semibold leading-tight">{value}</p>
      {hint && <p className="text-xs text-muted-foreground">{hint}</p>}
    </div>
  )
}

/** Quản trị AI: hội thoại, prompt hệ thống và kho tài liệu RAG. */
export function AiAdminPage() {
  const [tab, setTab] = useState<TabKey>('conversations')

  return (
    <div className="space-y-5">
      <PageHeader
        title="Quản lý AI"
        description="Xem hội thoại với trợ lý, chỉnh nội dung prompt và quản lý kho tài liệu RAG."
      />

      <div className="flex flex-wrap gap-1.5 border-b pb-2">
        {TABS.map((item) => {
          const Icon = item.icon
          return (
            <button
              key={item.key}
              type="button"
              onClick={() => setTab(item.key)}
              className={cn(
                'inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 text-sm font-medium transition-colors',
                tab === item.key
                  ? 'bg-primary text-primary-foreground'
                  : 'text-muted-foreground hover:bg-accent hover:text-foreground',
              )}
            >
              <Icon className="h-4 w-4" />
              {item.label}
            </button>
          )
        })}
      </div>

      {tab === 'conversations' && <ConversationsTab />}
      {tab === 'prompts' && <PromptsTab />}
      {tab === 'documents' && <DocumentsTab />}
    </div>
  )
}

function ConversationDetailDialog({ id, onClose }: { id: string | null; onClose: () => void }) {
  const detail = useQuery({
    queryKey: queryKeys.adminAiConversation(id ?? ''),
    queryFn: () => aiAdminApi.conversation(id as string),
    enabled: !!id,
  })

  return (
    <Dialog
      open={!!id}
      onClose={onClose}
      title="Chi tiết hội thoại"
      description={detail.data ? `${detail.data.conversation.kind} · ${detail.data.conversation.title}` : undefined}
      className="max-w-2xl"
    >
      {detail.isLoading && <TableSkeleton rows={5} />}
      {detail.isError && <ErrorState error={detail.error} />}
      {detail.data && (
        <div className="max-h-[60vh] space-y-3 overflow-y-auto pr-1">
          {detail.data.messages.length === 0 && (
            <p className="text-sm text-muted-foreground">Hội thoại chưa có tin nhắn.</p>
          )}
          {detail.data.messages.map((message: AiMessageView) => (
            <div
              key={message.id}
              className={cn(
                'rounded-lg border p-3 text-sm',
                message.role === 'USER' ? 'bg-muted/40' : 'bg-background',
              )}
            >
              <div className="mb-1 flex items-center justify-between gap-2">
                <Badge variant={message.role === 'USER' ? 'outline' : 'info'}>{message.role}</Badge>
                <div className="flex items-center gap-2 text-xs text-muted-foreground">
                  {message.feedback === 'LIKE' && <ThumbsUp className="h-3.5 w-3.5 text-emerald-500" />}
                  {message.feedback === 'DISLIKE' && <ThumbsDown className="h-3.5 w-3.5 text-rose-500" />}
                  {formatDateTime(message.createdAt)}
                </div>
              </div>
              <p className="whitespace-pre-wrap break-words">{message.content}</p>
            </div>
          ))}
        </div>
      )}
    </Dialog>
  )
}

function ConversationsTab() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const [page, setPage] = useState(1)
  const [search, setSearch] = useState('')
  const [query, setQuery] = useState('')
  const [kind, setKind] = useState('')
  const [detailFor, setDetailFor] = useState<string | null>(null)
  const [pendingDelete, setPendingDelete] = useState<string | null>(null)

  const params = useMemo(
    () => ({ page, size: PAGE_SIZE, kind: kind || undefined, q: query || undefined }),
    [page, kind, query],
  )

  const conversations = useQuery({
    queryKey: queryKeys.adminAiConversations(params),
    queryFn: () => aiAdminApi.conversations(params),
    placeholderData: keepPreviousData,
  })

  const remove = useMutation({
    mutationFn: (id: string) => aiAdminApi.deleteConversation(id),
    onSuccess: () => {
      toast.success('Đã xoá hội thoại')
      setPendingDelete(null)
      void queryClient.invalidateQueries({ queryKey: ['ai', 'admin', 'conversations'] })
      void queryClient.invalidateQueries({ queryKey: queryKeys.aiOverview })
    },
    onError: (error: unknown) => toast.error('Không xoá được hội thoại', errorMessage(error)),
  })

  function submitSearch(event: FormEvent) {
    event.preventDefault()
    setPage(1)
    setQuery(search.trim())
  }

  return (
    <div className="space-y-4">
      <p className="text-sm text-muted-foreground">
        Xem lại các cuộc trò chuyện của người dùng, phản hồi hài lòng/không hài lòng và xoá khi cần.
      </p>
      <form onSubmit={submitSearch} className="flex flex-wrap items-center gap-2">
        <div className="relative min-w-[220px] flex-1">
          <Search className="absolute left-2.5 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
          <Input
            value={search}
            onChange={(event) => setSearch(event.target.value)}
            placeholder="Tìm theo tiêu đề hoặc email người dùng…"
            className="pl-8"
          />
        </div>
        <Select
          value={kind}
          onChange={(event) => {
            setKind(event.target.value)
            setPage(1)
          }}
          className="w-44"
        >
          <option value="">Tất cả loại</option>
          {KINDS.map((value) => (
            <option key={value} value={value}>
              {value}
            </option>
          ))}
        </Select>
        <Button type="submit" variant="outline">
          <Search className="h-4 w-4" /> Tìm
        </Button>
        {(query || kind) && (
          <Button
            type="button"
            variant="ghost"
            onClick={() => {
              setSearch('')
              setQuery('')
              setKind('')
              setPage(1)
            }}
          >
            Xoá lọc
          </Button>
        )}
      </form>

      {conversations.isLoading ? (
        <TableSkeleton rows={8} />
      ) : conversations.isError ? (
        <ErrorState error={conversations.error} onRetry={() => conversations.refetch()} />
      ) : conversations.data && conversations.data.items.length > 0 ? (
        <>
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>Loại</TableHead>
                <TableHead>Tiêu đề</TableHead>
                <TableHead>Tạo</TableHead>
                <TableHead>Cập nhật</TableHead>
                <TableHead className="text-right">Thao tác</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {conversations.data.items.map((conversation) => (
                <TableRow key={conversation.id}>
                  <TableCell>
                    <Badge variant="purple">{conversation.kind}</Badge>
                  </TableCell>
                  <TableCell className="max-w-[360px] truncate font-medium">{conversation.title}</TableCell>
                  <TableCell className="whitespace-nowrap text-muted-foreground">
                    {formatRelativeTime(conversation.createdAt) ?? '—'}
                  </TableCell>
                  <TableCell className="whitespace-nowrap text-muted-foreground">
                    {formatDateTime(conversation.updatedAt)}
                  </TableCell>
                  <TableCell>
                    <div className="flex justify-end gap-1">
                      <Button variant="ghost" size="sm" onClick={() => setDetailFor(conversation.id)}>
                        <Eye className="h-4 w-4" /> Xem
                      </Button>
                      <Button
                        variant="ghost"
                        size="sm"
                        className="text-destructive"
                        onClick={() => setPendingDelete(conversation.id)}
                      >
                        <Trash2 className="h-4 w-4" />
                      </Button>
                    </div>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
          <Pagination
            page={conversations.data.page}
            totalPages={conversations.data.totalPages}
            totalElements={conversations.data.totalElements}
            onPageChange={setPage}
          />
        </>
      ) : (
        <EmptyState icon={Activity} title="Chưa có hội thoại" description="Hội thoại AI sẽ hiển thị tại đây." />
      )}

      <ConversationDetailDialog id={detailFor} onClose={() => setDetailFor(null)} />
      <ConfirmDialog
        open={!!pendingDelete}
        title="Xoá hội thoại?"
        description="Toàn bộ tin nhắn của hội thoại sẽ bị xoá và không thể khôi phục."
        confirmLabel="Xoá"
        destructive
        loading={remove.isPending}
        onConfirm={() => pendingDelete && remove.mutate(pendingDelete)}
        onClose={() => setPendingDelete(null)}
      />
    </div>
  )
}

type SettingControl = 'text' | 'bool' | 'prompt'

interface SettingMeta {
  /** Nhóm hiển thị. */
  group: string
  label: string
  description: string
  control: SettingControl
  /** Ẩn hẳn khỏi UI (prompt cũ dùng cho luồng tư vấn đã gộp). */
  hidden?: boolean
}

/** Nhãn/mô tả/kiểu điều khiển thân thiện cho từng khoá cấu hình runtime. */
const SETTING_META: Record<string, SettingMeta> = {
  'ai.prompt.advisor_system': {
    group: 'Prompt',
    label: 'Cố vấn gộp',
    description: 'Prompt cho luồng tư vấn: trích tiêu chí và xếp hạng sách trong một lượt.',
    control: 'prompt',
  },
  'ai.prompt.rag_system': {
    group: 'Prompt',
    label: 'RAG tổng hợp',
    description: 'Prompt tổng hợp câu trả lời từ ngữ cảnh tài liệu.',
    control: 'prompt',
  },
  'ai.prompt.image_system': {
    group: 'Prompt',
    label: 'Phân tích ảnh',
    description: 'Prompt đọc nội dung ảnh/tài liệu người dùng tải lên.',
    control: 'prompt',
  },
  'ai.prompt.criteria_system': {
    group: 'Prompt',
    label: 'Trích tiêu chí (cũ)',
    description: '',
    control: 'prompt',
    hidden: true,
  },
  'ai.prompt.ranking_system': {
    group: 'Prompt',
    label: 'Xếp hạng (cũ)',
    description: '',
    control: 'prompt',
    hidden: true,
  },
}

function settingMeta(item: AiSettingItem): SettingMeta {
  return (
    SETTING_META[item.key] ?? {
      group: 'Khác',
      label: item.label || item.key,
      description: '',
      control: 'text',
    }
  )
}

function PromptsTab() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const [promptFor, setPromptFor] = useState<AiSettingItem | null>(null)
  const [promptDraft, setPromptDraft] = useState('')

  const settings = useQuery({
    queryKey: queryKeys.aiSettings,
    queryFn: () => aiAdminApi.settings(),
  })

  const save = useMutation({
    mutationFn: ({ key, value }: { key: string; value: string }) => aiAdminApi.updateSetting(key, value),
    onSuccess: (_data, variables) => {
      toast.success('Đã lưu prompt', variables.key)
      setPromptFor(null)
      void queryClient.invalidateQueries({ queryKey: queryKeys.aiSettings })
    },
    onError: (error: unknown) => toast.error('Không lưu được prompt', errorMessage(error)),
  })

  const reset = useMutation({
    mutationFn: (key: string) => aiAdminApi.deleteSetting(key),
    onSuccess: () => {
      toast.success('Đã khôi phục prompt gốc')
      void queryClient.invalidateQueries({ queryKey: queryKeys.aiSettings })
    },
    onError: (error: unknown) => toast.error('Không khôi phục được prompt', errorMessage(error)),
  })

  if (settings.isLoading) return <TableSkeleton rows={4} />
  if (settings.isError) return <ErrorState error={settings.error} onRetry={() => settings.refetch()} />

  const prompts = (settings.data ?? []).filter((item) => {
    const meta = settingMeta(item)
    return meta.control === 'prompt' && !meta.hidden
  })

  return (
    <div className="space-y-4">
      <p className="max-w-2xl text-sm text-muted-foreground">
        Nội dung hệ thống mà trợ lý dùng làm “khuôn mẫu” khi trả lời. Thay đổi có hiệu lực từ lượt AI kế tiếp.
      </p>

      {prompts.length === 0 ? (
        <EmptyState icon={FileText} title="Chưa có prompt" description="Prompt hệ thống sẽ hiển thị tại đây." />
      ) : (
        <Card>
          <CardHeader className="p-4 pb-1">
            <CardTitle className="flex items-center gap-2 text-sm">
              <FileText className="h-4 w-4 text-primary" /> Prompt hệ thống
            </CardTitle>
          </CardHeader>
          <CardContent className="space-y-2 p-4 pt-2">
            {prompts.map((item) => {
              const meta = settingMeta(item)
              return (
                <div
                  key={item.key}
                  className="flex flex-wrap items-center justify-between gap-2 rounded-lg border p-3"
                >
                  <div className="min-w-0 space-y-0.5">
                    <div className="flex flex-wrap items-center gap-2">
                      <FileText className="h-4 w-4 shrink-0 text-primary" />
                      <span className="text-sm font-medium">{meta.label}</span>
                      <Badge variant={item.overridden ? 'warning' : 'secondary'}>
                        {item.overridden ? 'Đã tuỳ chỉnh' : 'Mặc định'}
                      </Badge>
                    </div>
                    <p className="text-xs text-muted-foreground">{meta.description}</p>
                    <code className="text-xs text-muted-foreground">{item.key}</code>
                  </div>
                  <div className="flex shrink-0 gap-1">
                    <Button
                      variant="outline"
                      size="sm"
                      onClick={() => {
                        setPromptFor(item)
                        setPromptDraft(item.effectiveValue)
                      }}
                    >
                      <FileText className="h-4 w-4" /> Sửa
                    </Button>
                    {item.overridden && (
                      <Button
                        variant="ghost"
                        size="sm"
                        onClick={() => reset.mutate(item.key)}
                        disabled={reset.isPending}
                      >
                        <RotateCw className="h-4 w-4" /> Khôi phục
                      </Button>
                    )}
                  </div>
                </div>
              )
            })}
          </CardContent>
        </Card>
      )}

      <Dialog
        open={!!promptFor}
        onClose={() => setPromptFor(null)}
        title="Sửa prompt hệ thống"
        description={promptFor ? settingMeta(promptFor).label : undefined}
        className="max-w-3xl"
        footer={
          <>
            <Button variant="outline" onClick={() => setPromptFor(null)}>
              Huỷ
            </Button>
            <Button
              onClick={() => promptFor && save.mutate({ key: promptFor.key, value: promptDraft })}
              disabled={!promptFor || promptDraft === promptFor.effectiveValue || save.isPending}
            >
              Lưu
            </Button>
          </>
        }
      >
        <Textarea
          value={promptDraft}
          onChange={(event) => setPromptDraft(event.target.value)}
          rows={14}
          className="font-mono text-xs"
        />
      </Dialog>
    </div>
  )
}

/**
 * Tài liệu hệ thống/chính sách: upload PDF/Word/TXT không gắn sách; nội dung luôn được
 * nạp vào ngữ cảnh trợ lý (advisor + RAG) để trả lời câu hỏi về chính sách, quy định.
 */
function SystemDocumentsSection() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const [page, setPage] = useState(1)
  const [pendingDelete, setPendingDelete] = useState<string | null>(null)
  const fileInputRef = useRef<HTMLInputElement>(null)

  const documents = useQuery({
    queryKey: queryKeys.adminSystemDocuments(page),
    queryFn: () => aiAdminApi.systemDocuments(page, PAGE_SIZE),
    placeholderData: keepPreviousData,
  })

  const invalidate = () => {
    void queryClient.invalidateQueries({ queryKey: ['documents', 'system', 'admin'] })
    void queryClient.invalidateQueries({ queryKey: queryKeys.aiVectorStats })
  }

  const upload = useMutation({
    mutationFn: (file: File) => aiAdminApi.uploadSystemDocument(file),
    onSuccess: () => {
      toast.success('Đã tải tài liệu hệ thống lên')
      invalidate()
    },
    onError: (error: unknown) => toast.error('Không tải được tài liệu', errorMessage(error)),
  })

  const reindex = useMutation({
    mutationFn: (id: string) => aiAdminApi.reindexDocument(id),
    onSuccess: () => {
      toast.success('Đã xếp hàng xử lý lại')
      invalidate()
    },
    onError: (error: unknown) => toast.error('Không xử lý lại được', errorMessage(error)),
  })

  const retry = useMutation({
    mutationFn: (id: string) => aiAdminApi.retryDocument(id),
    onSuccess: () => {
      toast.success('Đã thử xử lý lại')
      invalidate()
    },
    onError: (error: unknown) => toast.error('Không thử lại được', errorMessage(error)),
  })

  const remove = useMutation({
    mutationFn: (id: string) => aiAdminApi.deleteDocument(id),
    onSuccess: () => {
      toast.success('Đã xoá tài liệu hệ thống')
      setPendingDelete(null)
      invalidate()
    },
    onError: (error: unknown) => toast.error('Không xoá được tài liệu', errorMessage(error)),
  })

  const busy = reindex.isPending || retry.isPending || upload.isPending

  const onPickFile = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0]
    if (file) {
      upload.mutate(file)
    }
    event.target.value = ''
  }

  return (
    <Card>
      <CardHeader className="flex flex-row items-center justify-between gap-3">
        <div>
          <CardTitle>Tài liệu hệ thống / chính sách</CardTitle>
          <p className="mt-1 text-sm text-muted-foreground">
            PDF, Word (.docx) hoặc văn bản (.txt, .md). Nội dung luôn được nạp vào ngữ cảnh trợ lý
            để trả lời câu hỏi về chính sách, quy định của cửa hàng.
          </p>
        </div>
        <div>
          <input
            ref={fileInputRef}
            type="file"
            accept=".pdf,.docx,.txt,.md"
            className="hidden"
            onChange={onPickFile}
          />
          <Button size="sm" disabled={upload.isPending} onClick={() => fileInputRef.current?.click()}>
            <Upload className="h-4 w-4" />
            {upload.isPending ? 'Đang tải lên…' : 'Tải tài liệu lên'}
          </Button>
        </div>
      </CardHeader>
      <CardContent>
        {documents.isLoading ? (
          <TableSkeleton rows={4} />
        ) : documents.isError ? (
          <ErrorState error={documents.error} onRetry={() => documents.refetch()} />
        ) : documents.data && documents.data.items.length > 0 ? (
          <>
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>Tệp</TableHead>
                  <TableHead>Trạng thái</TableHead>
                  <TableHead>Chunk</TableHead>
                  <TableHead>Index lần cuối</TableHead>
                  <TableHead className="text-right">Thao tác</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {documents.data.items.map((document) => (
                  <TableRow key={document.id}>
                    <TableCell className="max-w-[280px] truncate font-medium">{document.fileName}</TableCell>
                    <TableCell>
                      <div className="flex flex-col items-start gap-1">
                        <Badge variant={statusVariant(document.status)}>{document.status}</Badge>
                        {!document.sourceAvailable && (
                          <Badge variant="warning" className="text-[10px]">Mất file gốc</Badge>
                        )}
                      </div>
                    </TableCell>
                    <TableCell>{formatNumber(document.chunkCount)}</TableCell>
                    <TableCell className="whitespace-nowrap text-muted-foreground">
                      {document.lastIndexedAt ? formatDateTime(document.lastIndexedAt) : '—'}
                    </TableCell>
                    <TableCell>
                      <div className="flex justify-end gap-1">
                        {document.status === 'FAILED' && (
                          <Button
                            variant="ghost"
                            size="sm"
                            disabled={busy}
                            onClick={() => retry.mutate(document.id)}
                          >
                            <RotateCw className="h-4 w-4" /> Thử lại
                          </Button>
                        )}
                        <Button
                          variant="ghost"
                          size="sm"
                          disabled={busy || document.status === 'PROCESSING'}
                          onClick={() => reindex.mutate(document.id)}
                        >
                          <RefreshCw className="h-4 w-4" /> Xử lý lại
                        </Button>
                        <Button
                          variant="ghost"
                          size="sm"
                          className="text-destructive"
                          onClick={() => setPendingDelete(document.id)}
                        >
                          <Trash2 className="h-4 w-4" />
                        </Button>
                      </div>
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
            <Pagination
              page={documents.data.page}
              totalPages={documents.data.totalPages}
              totalElements={documents.data.totalElements}
              onPageChange={setPage}
            />
          </>
        ) : (
          <EmptyState
            icon={FileText}
            title="Chưa có tài liệu hệ thống"
            description="Tải lên PDF/Word/TXT chứa chính sách đổi trả, vận chuyển, thanh toán… để trợ lý trả lời chính xác."
          />
        )}
      </CardContent>

      <ConfirmDialog
        open={!!pendingDelete}
        title="Xoá tài liệu hệ thống?"
        description="Tài liệu và các đoạn văn bản liên quan sẽ bị xoá khỏi ngữ cảnh trợ lý."
        confirmLabel="Xoá"
        destructive
        loading={remove.isPending}
        onConfirm={() => pendingDelete && remove.mutate(pendingDelete)}
        onClose={() => setPendingDelete(null)}
      />
    </Card>
  )
}

function DocumentsTab() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const [page, setPage] = useState(1)
  const [pendingDelete, setPendingDelete] = useState<string | null>(null)

  const stats = useQuery({
    queryKey: queryKeys.aiVectorStats,
    queryFn: () => aiAdminApi.vectorStats(),
    refetchInterval: 15000,
  })

  const documents = useQuery({
    queryKey: queryKeys.adminDocuments(page),
    queryFn: () => aiAdminApi.documents(page, PAGE_SIZE),
    placeholderData: keepPreviousData,
  })

  const invalidate = () => {
    void queryClient.invalidateQueries({ queryKey: ['documents', 'admin'] })
    void queryClient.invalidateQueries({ queryKey: queryKeys.aiVectorStats })
    void queryClient.invalidateQueries({ queryKey: queryKeys.aiOverview })
  }

  const reindex = useMutation({
    mutationFn: (id: string) => aiAdminApi.reindexDocument(id),
    onSuccess: () => {
      toast.success('Đã xếp hàng index lại')
      invalidate()
    },
    onError: (error: unknown) => toast.error('Không index lại được', errorMessage(error)),
  })

  const retry = useMutation({
    mutationFn: (id: string) => aiAdminApi.retryDocument(id),
    onSuccess: () => {
      toast.success('Đã thử xử lý lại')
      invalidate()
    },
    onError: (error: unknown) => toast.error('Không thử lại được', errorMessage(error)),
  })

  const remove = useMutation({
    mutationFn: (id: string) => aiAdminApi.deleteDocument(id),
    onSuccess: () => {
      toast.success('Đã xoá tài liệu')
      setPendingDelete(null)
      invalidate()
    },
    onError: (error: unknown) => toast.error('Không xoá được tài liệu', errorMessage(error)),
  })

  const busy = reindex.isPending || retry.isPending

  return (
    <div className="space-y-4">
      <p className="text-sm text-muted-foreground">
        Kho tài liệu dùng cho truy hồi RAG. Theo dõi trạng thái nhúng vector, index lại hoặc xoá tài liệu.
      </p>
      {stats.data && (
        <div className="grid gap-3 sm:grid-cols-3 lg:grid-cols-6">
          <Stat label="Tài liệu" value={formatNumber(stats.data.documents.total)} />
          <Stat label="Hoàn tất" value={formatNumber(stats.data.documents.completed)} />
          <Stat label="Đang xử lý" value={formatNumber(stats.data.documents.processing)} />
          <Stat label="Chờ" value={formatNumber(stats.data.documents.pending)} />
          <Stat label="Thất bại" value={formatNumber(stats.data.documents.failed)} />
          <Stat label="Chunk" value={formatNumber(stats.data.documents.chunks)} />
        </div>
      )}

      {documents.isLoading ? (
        <TableSkeleton rows={8} />
      ) : documents.isError ? (
        <ErrorState error={documents.error} onRetry={() => documents.refetch()} />
      ) : documents.data && documents.data.items.length > 0 ? (
        <>
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>Sách</TableHead>
                <TableHead>Tệp</TableHead>
                <TableHead>Trạng thái</TableHead>
                <TableHead>Chunk</TableHead>
                <TableHead>Index lần cuối</TableHead>
                <TableHead className="text-right">Thao tác</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {documents.data.items.map((document) => (
                <TableRow key={document.id}>
                  <TableCell className="max-w-[240px] truncate font-medium">{document.bookTitle}</TableCell>
                  <TableCell className="max-w-[220px] truncate text-muted-foreground">{document.fileName}</TableCell>
                  <TableCell>
                    <div className="flex flex-col items-start gap-1">
                      <Badge variant={statusVariant(document.status)}>{document.status}</Badge>
                      {!document.sourceAvailable && (
                        <Badge variant="warning" className="text-[10px]">Mất file gốc</Badge>
                      )}
                    </div>
                  </TableCell>
                  <TableCell>{formatNumber(document.chunkCount)}</TableCell>
                  <TableCell className="whitespace-nowrap text-muted-foreground">
                    {document.lastIndexedAt ? formatDateTime(document.lastIndexedAt) : '—'}
                  </TableCell>
                  <TableCell>
                    <div className="flex justify-end gap-1">
                      {document.status === 'FAILED' && (
                        <Button
                          variant="ghost"
                          size="sm"
                          disabled={busy}
                          title={
                            document.sourceAvailable
                              ? 'Thử trích xuất lại PDF và nhúng lại vector'
                              : 'Thiếu tệp PDF gốc: chỉ nhúng lại vector từ chunk hiện có'
                          }
                          onClick={() => retry.mutate(document.id)}
                        >
                          <RotateCw className="h-4 w-4" /> Thử lại
                        </Button>
                      )}
                      <Button
                        variant="ghost"
                        size="sm"
                        disabled={busy || document.status === 'PROCESSING'}
                        title={
                          document.sourceAvailable
                            ? 'Trích xuất lại PDF rồi nhúng lại toàn bộ vector'
                            : 'Thiếu tệp PDF gốc: chỉ nhúng lại vector từ chunk hiện có, không thể đổi nội dung tài liệu'
                        }
                        onClick={() => reindex.mutate(document.id)}
                      >
                        <RefreshCw className="h-4 w-4" />
                        {document.sourceAvailable ? 'Index lại' : 'Re-embed'}
                      </Button>
                      <Button
                        variant="ghost"
                        size="sm"
                        className="text-destructive"
                        onClick={() => setPendingDelete(document.id)}
                      >
                        <Trash2 className="h-4 w-4" />
                      </Button>
                    </div>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
          <Pagination
            page={documents.data.page}
            totalPages={documents.data.totalPages}
            totalElements={documents.data.totalElements}
            onPageChange={setPage}
          />
        </>
      ) : (
        <EmptyState
          icon={Database}
          title="Chưa có tài liệu"
          description="Tải PDF cho sách trong trang Sách để xây dựng kho tri thức RAG."
        />
      )}

      <ConfirmDialog
        open={!!pendingDelete}
        title="Xoá tài liệu?"
        description="Tài liệu, chunk và vector liên quan sẽ bị xoá."
        confirmLabel="Xoá"
        destructive
        loading={remove.isPending}
        onConfirm={() => pendingDelete && remove.mutate(pendingDelete)}
        onClose={() => setPendingDelete(null)}
      />

      <SystemDocumentsSection />
    </div>
  )
}
