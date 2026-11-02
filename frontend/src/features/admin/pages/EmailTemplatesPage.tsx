import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useBlocker } from 'react-router-dom'
import {
  AlertTriangle,
  Eye,
  Info,
  Laptop,
  Mail,
  MailWarning,
  Pencil,
  RotateCcw,
  Save,
  Send,
  Smartphone,
  Sparkles,
  Undo2,
  Variable,
} from 'lucide-react'
import { emailTemplatesApi } from '@/api/emailTemplates.ts'
import { errorMessage } from '@/api/client.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { cn } from '@/lib/utils.ts'
import { formatDateTime } from '@/lib/format.ts'
import type {
  EmailTemplateResponse,
  EmailTemplateVariable,
} from '@/types/emailTemplate.ts'
import { useAuth } from '@/app/hooks/useAuth.ts'
import { useDebounce } from '@/app/hooks/useDebounce.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { AdminButton } from '@/features/admin/ui/AdminButton.tsx'
import { ConfirmDialog } from '@/features/shared/ui/ConfirmDialog.tsx'
import { ErrorState } from '@/features/shared/ui/ErrorState.tsx'
import { Field } from '@/features/shared/ui/Field.tsx'
import { PageHeader } from '@/features/shared/ui/PageHeader.tsx'
import { Textarea } from '@/features/shared/ui/Textarea.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'

const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

/** Chèn biến tại con trỏ chuột trong textarea. */
function insertAtCursor(
  element: HTMLTextAreaElement | null,
  text: string,
): { value: string; caret: number } {
  const value = element?.value ?? ''
  if (!element) {
    return { value: value + text, caret: (value + text).length }
  }
  const start = element.selectionStart ?? value.length
  const end = element.selectionEnd ?? value.length
  const next = value.slice(0, start) + text + value.slice(end)
  return { value: next, caret: start + text.length }
}

/** Trạng thái soạn thảo của một loại email. */
interface DraftState {
  subject: string
  blocks: Record<string, string>
  variables: Record<string, string>
}

function draftFromTemplate(template: EmailTemplateResponse): DraftState {
  const blocks: Record<string, string> = {}
  for (const block of template.blocks) {
    blocks[block.key] = block.text
  }
  return { subject: template.subject, blocks, variables: {} }
}

function draftSignature(draft: DraftState): string {
  return JSON.stringify([draft.subject, draft.blocks, draft.variables])
}

/** Trích tên placeholder {{name}} (kể cả {{b.block}}) trong một đoạn văn, ngăn trùng. */
function placeholdersIn(text: string): string[] {
  const names: string[] = []
  const re = /{{\s*([^}\s]+)\s*}}/g
  let match: RegExpExecArray | null
  while ((match = re.exec(text))) {
    const name = match[1].trim()
    if (name && !names.includes(name)) {
      names.push(name)
    }
  }
  return names
}

/**
 * Quản lý câu chữ các đoạn văn trong email (docs/17): chọn loại email bên trái, soạn từng
 * đoạn văn ở giữa, xem thử/gửi thử bên phải. Khung email nằm trong mã nguồn nên ở đây
 * chỉ sửa được chữ; bản sửa lưu trong DB nên không mất khi deploy.
 *
 * Bản nháp được bảo vệ: khi còn thay đổi chưa lưu, đổi loại email hoặc rời trang sẽ bị hỏi
 * lại; preview tự làm mới sau khi soạn và placeholder chưa khai báo được báo ngay trên màn hình.
 */
export function EmailTemplatesPage() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const { user } = useAuth()

  const templates = useQuery({
    queryKey: queryKeys.emailTemplates,
    queryFn: () => emailTemplatesApi.list(),
  })

  const [selectedKey, setSelectedKey] = useState<string>('')
  const [draft, setDraft] = useState<DraftState | null>(null)
  const [preview, setPreview] = useState<{ subject: string; html: string; text: string } | null>(null)
  const [showPreview, setShowPreview] = useState(true)
  const [previewDevice, setPreviewDevice] = useState<'desktop' | 'mobile'>('desktop')
  const [confirmReset, setConfirmReset] = useState(false)
  const [pendingSwitchKey, setPendingSwitchKey] = useState<string | null>(null)
  const [confirmLeave, setConfirmLeave] = useState(false)
  const [recipientEmail, setRecipientEmail] = useState('')
  const subjectRef = useRef<HTMLTextAreaElement>(null)
  const blockRefs = useRef<Record<string, HTMLTextAreaElement | null>>({})
  // Đoạn văn admin vừa bấm vào — nơi các biến sẽ được chèn.
  const [activeBlockKey, setActiveBlockKey] = useState<string>('')
  const lastPreviewSigRef = useRef('')
  const draftRef = useRef<DraftState | null>(null)
  const activeKeyRef = useRef('')

  const active = useMemo(
    () => templates.data?.find((t) => t.key === selectedKey) ?? null,
    [templates.data, selectedKey],
  )
  draftRef.current = draft
  activeKeyRef.current = active?.key ?? ''

  /** Draft có khác bản đang lưu trên server không (biến dữ liệu không tính, chỉ là dữ liệu xem thử). */
  const dirty = useMemo(() => {
    if (!draft || !active) return false
    if (draft.subject !== active.subject) return true
    return active.blocks.some((b) => (draft.blocks[b.key] ?? '') !== b.text)
  }, [draft, active])

  const applyTemplate = useCallback((template: EmailTemplateResponse) => {
    setSelectedKey(template.key)
    setDraft(draftFromTemplate(template))
    setActiveBlockKey(template.blocks[0]?.key ?? '')
    setPreview(null)
    lastPreviewSigRef.current = ''
  }, [])

  // Chọn template đầu tiên khi danh sách về; nạp lại bản đang lưu mỗi khi đổi loại email.
  useEffect(() => {
    if (!templates.data || templates.data.length === 0) return
    if (templates.data.some((t) => t.key === selectedKey)) return
    applyTemplate(templates.data[0])
  }, [templates.data, selectedKey, applyTemplate])

  /** Chuyển template: nếu còn thay đổi chưa lưu thì hỏi trước. */
  const selectTemplate = (template: EmailTemplateResponse) => {
    if (active && dirty && template.key !== active.key) {
      setPendingSwitchKey(template.key)
      return
    }
    applyTemplate(template)
  }

  // Chặn rời trang trong app khi còn thay đổi chưa lưu.
  const blocker = useBlocker(useCallback(() => dirty, [dirty]))
  useEffect(() => {
    if (blocker.state === 'blocked') {
      setConfirmLeave(true)
    }
  }, [blocker.state])

  // Cảnh báo trước khi đóng tab / refresh trình duyệt.
  useEffect(() => {
    if (!dirty) return
    const handler = (event: BeforeUnloadEvent) => {
      event.preventDefault()
      event.returnValue = ''
    }
    window.addEventListener('beforeunload', handler)
    return () => window.removeEventListener('beforeunload', handler)
  }, [dirty])

  const save = useMutation({
    mutationFn: ({ key, state }: { key: string; state: DraftState }) =>
      emailTemplatesApi.update(key, { subject: state.subject, blocks: state.blocks }),
    onSuccess: async (saved, { state }) => {
      // Nạp lại để nhãn nguồn chuyển sang "ĐÃ SỬA" và giá trị đã lưu là bản chuẩn;
      // giữ lại biến dữ liệu xem thử mà admin đang điền để không mất ngữ cảnh.
      await queryClient.invalidateQueries({ queryKey: queryKeys.emailTemplates })
      const fresh = queryClient.getQueryData<EmailTemplateResponse[]>(queryKeys.emailTemplates)
      const stored = fresh?.find((t) => t.key === saved.key)
      if (stored) {
        const next = draftFromTemplate(stored)
        next.variables = state.variables
        setDraft(next)
      }
      toast.success(`Đã lưu câu chữ “${saved.displayName}”`)
    },
    onError: (error) => toast.error('Không lưu được câu chữ', errorMessage(error)),
  })

  const reset = useMutation({
    mutationFn: (key: string) => emailTemplatesApi.reset(key),
    onSuccess: async (_, key) => {
      setConfirmReset(false)
      // Chờ refetch xong rồi mới nạp draft, nếu không textarea sẽ vẫn hiện bản vừa xoá.
      await queryClient.invalidateQueries({ queryKey: queryKeys.emailTemplates })
      const fresh = queryClient.getQueryData<EmailTemplateResponse[]>(queryKeys.emailTemplates)
      const template = fresh?.find((t) => t.key === key)
      if (template) setDraft(draftFromTemplate(template))
      setPreview(null)
      lastPreviewSigRef.current = ''
      toast.success('Đã khôi phục câu chữ về bản mặc định trong mã nguồn')
    },
    onError: (error) => {
      setConfirmReset(false)
      toast.error('Không khôi phục được', errorMessage(error))
    },
  })

  const runPreview = useMutation({
    mutationFn: ({ key, state }: { key: string; state: DraftState }) =>
      emailTemplatesApi.preview(key, {
        subject: state.subject,
        blocks: state.blocks,
        variables: state.variables,
      }),
    onSuccess: (result) => {
      setPreview(result)
      setShowPreview(true)
      lastPreviewSigRef.current = draftSignatureValue
    },
    onError: (error) => toast.error('Không xem thử được', errorMessage(error)),
  })

  const sendTest = useMutation({
    mutationFn: ({ key, state }: { key: string; state: DraftState }) =>
      emailTemplatesApi.sendTest(key, {
        subject: state.subject,
        blocks: state.blocks,
        variables: state.variables,
        to: recipientEmail.trim() || null,
      }),
    onSuccess: () => {
      const to = recipientEmail.trim() || user?.email || 'địa chỉ của bạn'
      toast.success(`Đã gửi email thử về ${to}. Hãy kiểm tra hộp thư.`)
    },
    onError: (error) => toast.error('Không gửi được email thử', errorMessage(error)),
  })

  const sendTestNow = () => {
    const to = recipientEmail.trim()
    if (to && !EMAIL_RE.test(to)) {
      toast.error('Email nhận thử không hợp lệ')
      return
    }
    if (active && draft) {
      sendTest.mutate({ key: active.key, state: draft })
    }
  }

  const setSubject = (value: string) => setDraft((d) => (d ? { ...d, subject: value } : d))
  const setBlock = (key: string, value: string) =>
    setDraft((d) => (d ? { ...d, blocks: { ...d.blocks, [key]: value } } : d))
  const setVariable = (name: string, value: string) =>
    setDraft((d) => (d ? { ...d, variables: { ...d.variables, [name]: value } } : d))

  /** Trả một đoạn văn về câu chữ mặc định trong mã nguồn (chưa lưu thì chỉ sửa trên màn hình). */
  const revertBlock = (key: string) => {
    const block = active?.blocks.find((b) => b.key === key)
    if (!block) return
    setBlock(key, block.defaultText)
  }

  /**
   * Chèn biến vào đoạn văn đang bấm vào, hoặc vào tiêu đề nếu đang bấm ở ô tiêu đề.
   * Biến chứa HTML dựng sẵn bị loại khỏi danh sách chèn vì server không cho dùng trong văn bản.
   */
  const insertVariable = (variable: EmailTemplateVariable, target: 'subject' | string) => {
    if (!draft) return
    const placeholder = `{{${variable.name}}}`
    if (target === 'subject') {
      const result = insertAtCursor(subjectRef.current, placeholder)
      setSubject(result.value)
    } else {
      const key = target || activeBlockKey
      const result = insertAtCursor(blockRefs.current[key] ?? null, placeholder)
      setBlock(key, result.value)
    }
    toast.success(`Đã chèn ${placeholder}`)
  }

  const draftSignatureValue = useMemo(() => (draft ? draftSignature(draft) : ''), [draft])
  const debouncedDraftSig = useDebounce(draftSignatureValue, 600)
  const runPreviewRef = useRef(runPreview)
  runPreviewRef.current = runPreview

  // Preview tự làm mới khi admin sửa hoặc tự động tải lần đầu khi chọn template
  useEffect(() => {
    if (!debouncedDraftSig || !draftRef.current || !activeKeyRef.current) return
    if (debouncedDraftSig === lastPreviewSigRef.current) return
    lastPreviewSigRef.current = debouncedDraftSig
    runPreviewRef.current.mutate({ key: activeKeyRef.current, state: draftRef.current })
  }, [debouncedDraftSig])

  const knownPlaceholder = useCallback(
    (name: string): boolean => {
      if (name.startsWith('b.') && (active?.blocks.some((b) => b.key === name.slice(2)) ?? false)) {
        return true
      }
      return active?.variables.some((v) => v.name === name) ?? false
    },
    [active],
  )

  /** Rà placeholder chưa khai báo trong bản nháp (server sẽ từ chối khi lưu). */
  const lint = useMemo(() => {
    const byField: Record<string, string[]> = {}
    const unknowns: string[] = []
    if (!draft || !active) return { byField, unknowns }
    const scan = (field: string, text: string) => {
      const unknown = placeholdersIn(text).filter((name) => !knownPlaceholder(name))
      if (unknown.length) {
        byField[field] = unknown
      }
    }
    scan('subject', draft.subject)
    for (const block of active.blocks) {
      scan(block.key, draft.blocks[block.key] ?? '')
    }
    for (const names of Object.values(byField)) {
      for (const name of names) {
        if (!unknowns.includes(name)) unknowns.push(name)
      }
    }
    return { byField, unknowns }
  }, [draft, active, knownPlaceholder])

  const requiredEmpty = useMemo(() => {
    if (!draft || !active) return []
    return active.blocks.filter((b) => b.required && !(draft.blocks[b.key] ?? '').trim())
  }, [draft, active])

  const fieldError = (key: string): string | undefined => {
    const unknown = lint.byField[key]
    if (unknown?.length) {
      return `Placeholder chưa khai báo: ${unknown.map((n) => `{{${n}}}`).join(', ')}`
    }
    const block = active?.blocks.find((b) => b.key === key)
    if (block?.required && !(draft?.blocks[key] ?? '').trim()) {
      return 'Bắt buộc có nội dung.'
    }
    return undefined
  }

  const canSave =
    !!active && !!draft && requiredEmpty.length === 0 && lint.unknowns.length === 0 && !save.isPending

  // Phím tắt Ctrl/Cmd + S.
  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      if (!(event.ctrlKey || event.metaKey) || event.key.toLowerCase() !== 's') return
      if (!active || !draft) return
      event.preventDefault()
      if (canSave && !save.isPending) {
        save.mutate({ key: active.key, state: draft })
      } else if (!canSave) {
        toast.error('Chưa thể lưu', 'Vui lòng sửa các mục đang báo lỗi bên dưới.')
      }
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [active, draft, canSave, save, toast])

  if (templates.isLoading) {
    return <div className="py-20 text-center text-sm text-muted-foreground">Đang tải câu chữ email…</div>
  }
  if (templates.isError) {
    return <ErrorState error={templates.error} onRetry={() => templates.refetch()} />
  }
  if (!templates.data || templates.data.length === 0 || !active || !draft) {
    return <div className="py-20 text-center text-sm text-muted-foreground">Chưa có template email nào.</div>
  }

  const isOverridden = active.source === 'OVERRIDE'
  const insertableVariables = active.variables.filter((variable) => !variable.rawHtml)
  const canSendTest =
    draft.subject.trim().length > 0 &&
    active.blocks.some((b) => (draft.blocks[b.key] ?? '').trim().length > 0)
  const hasUnsaved = dirty
  const requiredEmptyNames = requiredEmpty.map((b) => b.label).join(', ')

  return (
    <div className="space-y-6">
      <PageHeader
        title="Template email"
        description="Tuỳ chỉnh nội dung và thông điệp gửi tới khách hàng. Hỗ trợ xem trước linh hoạt trên Desktop / Mobile và gửi thử nghiệm thời gian thực."
      />

      <div className="grid gap-5 xl:grid-cols-[260px_minmax(0,1fr)]">
        {/* ============ Cột 1: danh sách loại email ============ */}
        <div className="space-y-2">
          <p className="px-1 text-[11px] font-bold uppercase tracking-wider text-muted-foreground">
            Loại email
          </p>
          {templates.data.map((template) => {
            const isActive = template.key === active.key
            const unsaved = isActive && hasUnsaved
            return (
              <button
                key={template.key}
                type="button"
                onClick={() => selectTemplate(template)}
                aria-current={isActive ? 'page' : undefined}
                className={cn(
                  'w-full rounded-xl border px-3 py-2.5 text-left transition-colors',
                  isActive
                    ? 'border-primary bg-primary/5 shadow-xs'
                    : 'border-border bg-card hover:border-primary/40 hover:bg-muted/40',
                )}
              >
                <div className="flex items-center justify-between gap-2">
                  <span className="truncate text-sm font-semibold text-foreground">
                    {template.displayName}
                  </span>
                  {unsaved ? (
                    <span className="shrink-0 rounded-full bg-amber-100 px-1.5 py-0.5 text-[10px] font-bold text-amber-700">
                      CHƯA LƯU
                    </span>
                  ) : (
                    template.source === 'OVERRIDE' && (
                      <span className="shrink-0 rounded-full bg-amber-100 px-1.5 py-0.5 text-[10px] font-bold text-amber-700">
                        ĐÃ SỬA
                      </span>
                    )
                  )}
                </div>
                <p className="mt-0.5 line-clamp-2 text-xs text-muted-foreground">
                  {template.description}
                </p>
                {template.source === 'OVERRIDE' && template.updatedAt && (
                  <p className="mt-1 text-[11px] text-muted-foreground">
                    Sửa lần cuối {formatDateTime(template.updatedAt)}
                  </p>
                )}
              </button>
            )
          })}
        </div>

        {/* ============ Cột 2: soạn thảo + preview ============ */}
        <div className="min-w-0 space-y-4">
          <div className="flex flex-wrap items-start justify-between gap-3 rounded-xl border bg-card p-4 shadow-xs">
            <div className="min-w-0">
              <h2 className="flex items-center gap-2 text-base font-bold text-foreground">
                <Mail className="h-4 w-4 text-primary" />
                {active.displayName}
              </h2>
              <p className="mt-0.5 text-xs text-muted-foreground">{active.description}</p>
              <p
                className={cn(
                  'mt-1 flex flex-wrap items-center gap-1.5 text-[11px]',
                  hasUnsaved ? 'font-medium text-amber-700' : 'text-muted-foreground',
                )}
              >
                {hasUnsaved ? (
                  <>
                    <Pencil className="h-3 w-3 text-amber-600" />
                    <span>Bản nháp đang sửa dở — chưa lưu</span>
                    {isOverridden && active.updatedAt && (
                      <span>· bản đang dùng cập nhật {formatDateTime(active.updatedAt)}</span>
                    )}
                  </>
                ) : isOverridden ? (
                  <>
                    <Pencil className="h-3 w-3 text-amber-600" />
                    <span>Đang dùng bản bạn sửa</span>
                    {active.updatedAt && <span>· cập nhật {formatDateTime(active.updatedAt)}</span>}
                  </>
                ) : (
                  <>
                    <Info className="h-3 w-3" />
                    <span>Đang dùng câu chữ mặc định trong mã nguồn (chưa bị sửa)</span>
                  </>
                )}
              </p>
            </div>
            <div className="flex shrink-0 flex-wrap items-center gap-2">
              {hasUnsaved && (
                <span className="rounded-full bg-amber-100 px-2 py-1 text-[11px] font-bold text-amber-700">
                  Chưa lưu
                </span>
              )}
              <AdminButton
                variant="outline"
                size="sm"
                disabled={!isOverridden || reset.isPending}
                loading={reset.isPending}
                title={
                  isOverridden
                    ? 'Xoá bản sửa, dùng lại câu chữ mặc định'
                    : 'Đang dùng câu chữ mặc định'
                }
                onClick={() => setConfirmReset(true)}
                className="gap-1.5"
              >
                <RotateCcw className="h-3.5 w-3.5" />
                Khôi phục mặc định
              </AdminButton>
              <div
                className="flex items-center gap-1.5 rounded-lg border border-input bg-transparent px-2.5"
                title="Email nhận thư thử; để trống thì gửi về email của bạn."
              >
                <Mail className="h-3.5 w-3.5 shrink-0 text-muted-foreground" />
                <Input
                  type="email"
                  value={recipientEmail}
                  onChange={(e) => setRecipientEmail(e.target.value)}
                  placeholder={user?.email ?? 'Email nhận thử'}
                  spellCheck={false}
                  aria-label="Email nhận thử"
                  className="h-8 w-40 border-0 bg-transparent px-0 py-0 font-mono text-xs shadow-none focus-visible:ring-0"
                />
              </div>
              <AdminButton
                variant="outline"
                size="sm"
                disabled={!canSendTest || sendTest.isPending}
                loading={sendTest.isPending}
                onClick={sendTestNow}
                className="gap-1.5"
              >
                <Send className="h-3.5 w-3.5" />
                Gửi thử
              </AdminButton>
              <AdminButton
                size="sm"
                disabled={!canSave}
                loading={save.isPending}
                title={
                  !canSave
                    ? requiredEmpty.length > 0
                      ? `Các đoạn bắt buộc còn trống: ${requiredEmptyNames}`
                      : lint.unknowns.length > 0
                        ? `Placeholder chưa khai báo: ${lint.unknowns.map((n) => `{{${n}}}`).join(', ')}`
                        : undefined
                    : 'Lưu bản nháp (Ctrl/Cmd + S)'
                }
                onClick={() => save.mutate({ key: active.key, state: draft })}
                className="gap-1.5"
              >
                <Save className="h-3.5 w-3.5" />
                Lưu
              </AdminButton>
            </div>
          </div>

          {(lint.unknowns.length > 0 || requiredEmpty.length > 0) && (
            <div className="flex items-start gap-2 rounded-xl border border-amber-300 bg-amber-50 p-3 text-amber-800">
              <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
              <div className="min-w-0 text-xs leading-relaxed">
                <p className="font-semibold">Bản này chưa hợp lệ để lưu</p>
                {requiredEmpty.length > 0 && (
                  <p>
                    Đoạn bắt buộc còn trống:{' '}
                    <span className="font-semibold">{requiredEmptyNames}</span>.
                  </p>
                )}
                {lint.unknowns.length > 0 && (
                  <p>
                    Placeholder chưa khai báo:{' '}
                    <span className="font-mono font-semibold">
                      {lint.unknowns.map((n) => `{{${n}}}`).join(', ')}
                    </span>{' '}
                    — xem lại câu chữ đang soạn.
                  </p>
                )}
              </div>
            </div>
          )}

          <div className="grid gap-4 2xl:grid-cols-[minmax(0,1fr)_minmax(0,1fr)]">
            {/* Soạn từng đoạn văn */}
            <div className="min-w-0 space-y-4 rounded-xl border bg-card p-4 shadow-xs">
              <Field
                label="Tiêu đề email"
                htmlFor="email-template-subject"
                error={fieldError('subject')}
                hint="Hiện trên dòng tiêu đề của thư. Có thể dùng biến, ví dụ Mã đơn {{orderNumber}}."
              >
                <Textarea
                  id="email-template-subject"
                  ref={subjectRef}
                  value={draft.subject}
                  rows={2}
                  onFocus={() => setActiveBlockKey('')}
                  onChange={(e) => setSubject(e.target.value)}
                  aria-invalid={fieldError('subject') ? true : undefined}
                  className="font-medium"
                />
              </Field>

              <div>
                <p className="mb-1.5 flex items-center gap-1.5 text-sm font-medium text-foreground">
                  <Variable className="h-3.5 w-3.5 text-primary" />
                  Chèn biến vào đoạn văn
                </p>
                <div className="flex flex-wrap gap-1.5">
                  {insertableVariables.map((variable) => {
                    const isPayment = ['paymentStatus', 'paymentMethod', 'totalAmount'].includes(variable.name)
                    const isShipping = [
                      'shippingName',
                      'shippingPhone',
                      'shippingAddress',
                      'orderNumber',
                      'orderStatus',
                      'previousStatus',
                    ].includes(variable.name)
                    return (
                      <button
                        key={variable.name}
                        type="button"
                        onClick={() => insertVariable(variable, activeBlockKey || active.blocks[0].key)}
                        title={`${variable.label}: ${variable.example}`}
                        className={cn(
                          'inline-flex items-center gap-1 rounded-lg border px-2 py-1 font-mono text-xs transition-colors',
                          isPayment
                            ? 'border-emerald-500/30 bg-emerald-500/10 text-emerald-700 dark:text-emerald-400 hover:bg-emerald-500/20'
                            : isShipping
                            ? 'border-blue-500/30 bg-blue-500/10 text-blue-700 dark:text-blue-400 hover:bg-blue-500/20'
                            : 'border-border bg-muted/40 text-foreground hover:border-primary hover:bg-primary/10',
                        )}
                      >
                        <span>{`{{${variable.name}}}`}</span>
                        <span className="text-[10px] text-muted-foreground font-sans hidden sm:inline">
                          ({variable.label})
                        </span>
                      </button>
                    )
                  })}
                </div>
                <p className="mt-1.5 text-[11px] leading-relaxed text-muted-foreground">
                  Bấm để chèn vào đoạn văn bạn vừa bấm vào (hoặc vào tiêu đề nếu bạn đang bấm ở ô
                  tiêu đề). Khi gửi, giá trị biến được escape tự động nên chữ bạn gõ không làm vỡ
                  bố cục email.
                </p>
              </div>

              <div className="space-y-4 border-t pt-4">
                <p className="text-sm font-semibold text-foreground">Các đoạn văn trong email</p>
                {active.blocks.map((block) => {
                  const text = draft.blocks[block.key] ?? ''
                  const changed = text !== block.defaultText
                  const error = fieldError(block.key)
                  return (
                    <Field
                      key={block.key}
                      label={block.label}
                      htmlFor={`block-${block.key}`}
                      required={block.required}
                      error={error}
                      hint={
                        block.required
                          ? 'Bắt buộc có nội dung.'
                          : 'Xoá hết thì đoạn này không hiện trong email.'
                      }
                      action={
                        changed ? (
                          <button
                            type="button"
                            onClick={() => revertBlock(block.key)}
                            className="flex items-center gap-1 font-medium text-muted-foreground hover:text-foreground"
                          >
                            <Undo2 className="h-3 w-3" />
                            Về câu chữ gốc
                          </button>
                        ) : null
                      }
                    >
                      <Textarea
                        id={`block-${block.key}`}
                        ref={(element) => {
                          blockRefs.current[block.key] = element
                        }}
                        value={text}
                        rows={block.key === 'body' ? 4 : 2}
                        onFocus={() => setActiveBlockKey(block.key)}
                        onChange={(e) => setBlock(block.key, e.target.value)}
                        aria-invalid={error ? true : undefined}
                        className={cn('text-sm', block.key === 'buttonLabel' && 'font-medium')}
                      />
                      {changed && (
                        <p className="text-[11px] font-medium text-amber-700">
                          Đã sửa khác câu chữ gốc trong mã nguồn
                        </p>
                      )}
                    </Field>
                  )
                })}
              </div>
            </div>

            {/* Preview + test data */}
            <div className="min-w-0 space-y-4">
              <div className="rounded-xl border bg-card p-4 shadow-xs">
                <div className="mb-3 flex items-center justify-between gap-2">
                  <p className="flex items-center gap-1.5 text-sm font-semibold text-foreground">
                    <Eye className="h-3.5 w-3.5 text-primary" />
                    Xem thử
                    {runPreview.isPending && (
                      <span className="text-[11px] font-normal text-muted-foreground">
                        (đang làm mới…)
                      </span>
                    )}
                  </p>
                  <div className="flex items-center gap-2">
                    <AdminButton
                      variant="outline"
                      size="sm"
                      loading={runPreview.isPending}
                      onClick={() => runPreview.mutate({ key: active.key, state: draft })}
                    >
                      <Sparkles className="h-3.5 w-3.5 mr-1 text-primary" />
                      Cập nhật xem thử
                    </AdminButton>
                    <button
                      type="button"
                      onClick={() => setShowPreview((v) => !v)}
                      className="text-xs font-medium text-muted-foreground hover:text-foreground"
                    >
                      {showPreview ? 'Ẩn' : 'Hiện'}
                    </button>
                  </div>
                </div>

                {!showPreview ? null : preview ? (
                  <>
                    <div className="mb-3 flex items-center justify-between gap-2 flex-wrap">
                      <p className="min-w-0 flex-1 truncate rounded-lg bg-muted/50 px-3 py-1.5 text-xs">
                        <span className="font-semibold text-foreground">Tiêu đề: </span>
                        <span className="text-muted-foreground">{preview.subject || '(trống)'}</span>
                      </p>
                      {/* Desktop / Mobile Switcher */}
                      <div className="flex items-center rounded-lg border bg-muted/40 p-0.5 shrink-0">
                        <button
                          type="button"
                          onClick={() => setPreviewDevice('desktop')}
                          className={cn(
                            'flex items-center gap-1 rounded-md px-2.5 py-1 text-xs font-semibold transition-all',
                            previewDevice === 'desktop'
                              ? 'bg-background text-foreground shadow-2xs'
                              : 'text-muted-foreground hover:text-foreground',
                          )}
                          title="Xem thử giao diện máy tính"
                        >
                          <Laptop className="h-3.5 w-3.5" />
                          <span className="hidden sm:inline">Desktop</span>
                        </button>
                        <button
                          type="button"
                          onClick={() => setPreviewDevice('mobile')}
                          className={cn(
                            'flex items-center gap-1 rounded-md px-2.5 py-1 text-xs font-semibold transition-all',
                            previewDevice === 'mobile'
                              ? 'bg-background text-foreground shadow-2xs'
                              : 'text-muted-foreground hover:text-foreground',
                          )}
                          title="Xem thử giao diện điện thoại (375px)"
                        >
                          <Smartphone className="h-3.5 w-3.5" />
                          <span className="hidden sm:inline">Mobile</span>
                        </button>
                      </div>
                    </div>

                    {previewDevice === 'mobile' ? (
                      <div className="mx-auto max-w-[390px] rounded-[36px] border-[8px] border-slate-800 bg-slate-800 p-1.5 shadow-2xl transition-all">
                        {/* Dynamic Island mockup */}
                        <div className="mx-auto mb-1.5 mt-0.5 h-3.5 w-24 rounded-full bg-slate-900" />
                        <iframe
                          title={`Xem thử ${active.displayName} trên Mobile`}
                          sandbox=""
                          srcDoc={preview.html}
                          className="h-[580px] w-full rounded-[26px] border-0 bg-white dark:bg-slate-900"
                        />
                      </div>
                    ) : (
                      <div className="rounded-xl border bg-slate-100/70 p-2 shadow-inner">
                        <iframe
                          title={`Xem thử ${active.displayName} trên Desktop`}
                          sandbox=""
                          srcDoc={preview.html}
                          className="h-[600px] w-full rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-900 shadow-xs"
                        />
                      </div>
                    )}

                    <details className="mt-2 text-xs">
                      <summary className="cursor-pointer text-muted-foreground hover:text-foreground">
                        Xem bản plain-text (fallback cho app không đọc HTML)
                      </summary>
                      <pre className="mt-2 max-h-48 overflow-auto whitespace-pre-wrap rounded-lg bg-muted/60 p-3 font-mono text-[11px] leading-relaxed text-foreground">
                        {preview.text}
                      </pre>
                    </details>
                  </>
                ) : (
                  <div className="flex h-[560px] flex-col items-center justify-center gap-2 rounded-lg border border-dashed bg-muted/20 p-6 text-center">
                    <Eye className="h-6 w-6 text-muted-foreground" />
                    <p className="text-sm text-muted-foreground">
                      Đang chuẩn bị xem thử nội dung email…
                    </p>
                  </div>
                )}
              </div>

              <div className="rounded-xl border bg-card p-4 shadow-xs">
                <p className="mb-2 flex items-center gap-1.5 text-sm font-semibold text-foreground">
                  <MailWarning className="h-3.5 w-3.5 text-primary" />
                  Dữ liệu dùng để xem thử / gửi thử
                </p>
                <p className="mb-3 text-xs text-muted-foreground">
                  Để trống thì dùng giá trị mẫu mặc định. Các biến <span className="font-bold text-amber-700">HTML</span>{' '}
                  là khối hệ thống tự dựng (danh sách sách, ghi chú, lý do) — xem thử chỉ cần để trống.
                </p>
                <div className="space-y-2">
                  {active.variables.map((variable) => (
                    <Field key={variable.name} label={variable.label} htmlFor={`var-${variable.name}`}>
                      <Input
                        id={`var-${variable.name}`}
                        value={draft.variables[variable.name] ?? ''}
                        placeholder={variable.rawHtml ? '(hệ thống tự dựng)' : variable.example}
                        spellCheck={false}
                        disabled={variable.rawHtml}
                        onChange={(e) => setVariable(variable.name, e.target.value)}
                        className="font-mono text-xs"
                      />
                    </Field>
                  ))}
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>

      <ConfirmDialog
        open={confirmReset}
        title="Khôi phục câu chữ gốc?"
        description="Toàn bộ câu chữ bạn đã sửa cho loại email này sẽ bị xoá và hệ thống dùng lại câu chữ mặc định trong mã nguồn. Không thể hoàn tác."
        confirmLabel="Khôi phục"
        destructive
        loading={reset.isPending}
        onConfirm={() => reset.mutate(active.key)}
        onClose={() => setConfirmReset(false)}
      />

      <ConfirmDialog
        open={pendingSwitchKey !== null}
        title="Bỏ thay đổi chưa lưu?"
        description={`Bạn đang sửa câu chữ của “${active.displayName}” nhưng chưa lưu. Chuyển sang loại email khác sẽ bỏ các thay đổi này.`}
        confirmLabel="Bỏ thay đổi"
        destructive
        onConfirm={() => {
          const target = templates.data?.find((t) => t.key === pendingSwitchKey)
          if (target) applyTemplate(target)
          setPendingSwitchKey(null)
        }}
        onClose={() => setPendingSwitchKey(null)}
      />

      <ConfirmDialog
        open={confirmLeave}
        title="Rời trang khi còn thay đổi chưa lưu?"
        description="Câu chữ bạn đang sửa chưa được lưu. Rời trang bây giờ sẽ mất các thay đổi này."
        confirmLabel="Rời trang"
        destructive
        onConfirm={() => {
          blocker.proceed?.()
          setConfirmLeave(false)
        }}
        onClose={() => {
          blocker.reset?.()
          setConfirmLeave(false)
        }}
      />
    </div>
  )
}