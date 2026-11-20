import { useState, useRef, useEffect, useCallback, type FormEvent } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { motion } from 'framer-motion'
import { formatCurrency } from '@/lib/format.ts'
import {
  Send,
  Sparkles,
  Zap,
  Plus,
  Trash2,
  Pencil,
  Check,
  X,
  MessageSquare,
  PanelLeftClose,
  PanelLeft,
  Copy,
  CloudUpload,
  Search,
  Bot,
  RefreshCw,
  Paperclip,
  FileText,
  Image as ImageIcon,
  Loader2,
  ThumbsDown,
  ThumbsUp,
} from 'lucide-react'
import { aiApi, streamAdvise } from '@/api/ai.ts'
import { cartApi } from '@/api/cart.ts'
import { errorMessage } from '@/api/client.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { useAuth } from '@/app/hooks/useAuth.ts'
import { guestCartStore } from '@/features/cart/guest-cart.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import type {
  AiAdvisorResponse,
  AiAttachmentPart,
  AiChatTurnHistory,
  AiConversationDetail,
  ChatTurn,
} from '@/types/ai.ts'
import type { BookListResponse } from '@/types/catalog.ts'
import { Alert } from '@/features/shared/ui/Alert.tsx'
import { Button } from '@/features/shared/ui/Button.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { ConfirmDialog } from '@/features/shared/ui/ConfirmDialog.tsx'
import { UserAvatar } from '@/features/shared/ui/UserAvatar.tsx'
import { MicButton } from '@/features/shared/ui/MicButton.tsx'
import { cn } from '@/lib/utils.ts'

// Các thành phần chuyên sâu cho Premium AI Shopping Assistant
import { AiNetflixCard } from '@/features/ai/components/AiNetflixCard.tsx'
import { AiChatTypingIndicator } from '@/features/ai/components/AiChatTypingIndicator.tsx'
import { AiStreamingAnswer } from '@/features/ai/components/AiStreamingAnswer.tsx'

const STORAGE_KEY_PREFIX = 'Novera_ai_chat_sessions_v3'
const ACTIVE_SESSION_KEY_PREFIX = 'Novera_ai_active_session_v3'
const LEGACY_STORAGE_KEY = 'Novera_ai_chat_sessions_v2'
const LEGACY_ACTIVE_SESSION_KEY = 'Novera_ai_active_session_v2'

/** Khóa localStorage theo tài khoản — mỗi user có lịch sử trò chuyện riêng. */
function scopedKey(prefix: string, userId: string | undefined) {
  return userId ? `${prefix}:${userId}` : prefix
}

function sessionsStorageKey(userId: string | undefined) {
  return scopedKey(STORAGE_KEY_PREFIX, userId)
}

function activeSessionStorageKey(userId: string | undefined) {
  return scopedKey(ACTIVE_SESSION_KEY_PREFIX, userId)
}

/**
 * Avatar AI đồng nhất cho toàn bộ giao diện Chat:
 * Header, màn hình chào mừng, và các lượt trả lời của trợ lý.
 */
function AiAssistantAvatar({
  size = 'md',
  className,
}: {
  size?: 'sm' | 'md' | 'lg'
  className?: string
}) {
  const sizeMap = {
    sm: 'h-8 w-8',
    md: 'h-8 w-8 sm:h-9 sm:w-9',
    lg: 'h-14 w-14 sm:h-16 sm:w-16',
  }
  const iconMap = {
    sm: 'h-4 w-4',
    md: 'h-4 w-4 sm:h-4.5 sm:w-4.5',
    lg: 'h-7 w-7 sm:h-8 sm:w-8',
  }
  const dotMap = {
    sm: 'h-2 w-2 -bottom-0.5 -right-0.5',
    md: 'h-2 w-2 sm:h-2.5 sm:w-2.5 -bottom-0.5 -right-0.5',
    lg: 'h-3.5 w-3.5 -bottom-1 -right-1',
  }

  return (
    <div
      className={cn(
        'relative flex shrink-0 items-center justify-center rounded-xl bg-gradient-to-tr from-[#3155E8] via-indigo-600 to-sky-500 text-white shadow-md shadow-[#3155E8]/20 ring-2 ring-[#3155E8]/10',
        sizeMap[size],
        className,
      )}
    >
      <Bot className={iconMap[size]} />
      <span
        className={cn(
          'absolute rounded-full bg-emerald-500 ring-2 ring-background animate-pulse',
          dotMap[size],
        )}
      />
    </div>
  )
}

/**
 * 3 gợi ý câu hỏi bắt buộc theo yêu cầu + gợi ý nâng cao
 */
const SUGGESTED_PROMPTS = [
  'Tìm sách cho sinh viên IT',
  'Sách học Java từ cơ bản',
  'Sách dưới 200k',
  'So sánh Clean Code và Microservices',
  'Sách cho người mới bắt đầu lập trình',
  'Tài liệu chuẩn bị phỏng vấn Backend',
]

const STAGE_LABELS: Record<string, string> = {
  criteria: 'Đang phân tích nhu cầu và chân dung độc giả…',
  retrieval: 'Đang đối chiếu trong kho sách qua Vector DB…',
  ranking: 'Đang xếp hạng độ khớp và trích xuất lý do đề xuất…',
  processing: 'Đang chuẩn bị đề xuất Netflix-style…',
}

/** Định dạng file/ảnh được phép đính kèm (khớp backend /api/ai/attachments/analyze). */
const ATTACHMENT_ACCEPT =
  'image/png,image/jpeg,image/webp,image/gif,application/pdf,text/plain,text/markdown,.md,.txt'
const MAX_ATTACHMENTS = 5

const isImageMime = (mime: string) => mime.startsWith('image/')

/** File/ảnh đang chờ phân tích trong compose box. */
interface PendingAttachment {
  id: string
  name: string
  mimeType: string
  status: 'analyzing' | 'ready' | 'failed'
  content: string
  note?: string | null
}

/** Tái dựng các lượt chat từ lịch sử server (USER → ASSISTANT). */
function turnsFromDetail(detail: AiConversationDetail): ChatTurn[] {
  const turns: ChatTurn[] = []
  let pendingQuery: string | null = null
  for (const msg of detail.messages ?? []) {
    if (msg.role === 'USER') {
      pendingQuery = msg.content
    } else if (msg.role === 'ASSISTANT' && pendingQuery !== null) {
      let response: AiAdvisorResponse | null = null
      try {
        const parsedMeta = msg.meta ? (JSON.parse(msg.meta) as { advisor?: AiAdvisorResponse }) : null
        if (parsedMeta?.advisor) response = parsedMeta.advisor
      } catch {
        response = null
      }
      turns.push({
        id: `srv-${msg.id}`,
        query: pendingQuery,
        response,
        error: null,
        messageId: msg.id,
        feedback: msg.feedback === 'LIKE' || msg.feedback === 'DISLIKE' ? msg.feedback : null,
      })
      pendingQuery = null
    }
  }
  if (pendingQuery !== null) {
    turns.push({
      id: `srv-pending-${pendingQuery.length}`,
      query: pendingQuery,
      response: null,
      error: 'Câu trả lời chưa được lưu trên máy chủ.',
    })
  }
  return turns
}

export interface ChatSession {
  id: string
  title: string
  createdAt: number
  updatedAt: number
  turns: ChatTurn[]
  conversationId: string | null
}

function createNewSession(initialPrompt?: string): ChatSession {
  const id = crypto.randomUUID()
  return {
    id,
    title: initialPrompt ? initialPrompt.slice(0, 36) + '…' : 'Tư vấn sách mới',
    createdAt: Date.now(),
    updatedAt: Date.now(),
    turns: [],
    conversationId: null,
  }
}

function loadSessionsFromStorage(key: string): ChatSession[] {
  try {
    const raw = localStorage.getItem(key)
    if (!raw) return []
    const parsed = JSON.parse(raw)
    return Array.isArray(parsed) ? parsed : []
  } catch {
    return []
  }
}

function saveSessionsToStorage(key: string, sessions: ChatSession[]) {
  try {
    localStorage.setItem(key, JSON.stringify(sessions))
  } catch {
    // ignore storage quota errors
  }
}

/**
 * Ghép lịch sử phiên hiện tại thành history gửi kèm request (ngữ cảnh đa lượt cho
 * khách vãng lai — backend không lưu hội thoại khi không đăng nhập). Cắt 6 lượt
 * gần nhất, mỗi lượt tối đa 800 ký tự để không phình payload.
 */
function buildChatHistory(turns: ChatTurn[]): AiChatTurnHistory[] {
  const history: AiChatTurnHistory[] = []
  const recent = turns.slice(-6)
  for (const turn of recent) {
    if (turn.query?.trim()) {
      history.push({ role: 'USER', content: turn.query.trim().slice(0, 800) })
    }
    const message = turn.response?.message
    if (message?.trim()) {
      history.push({ role: 'ASSISTANT', content: message.trim().slice(0, 800) })
    }
  }
  return history
}

/**
 * AI NOVERA Shopping Assistant — Thế Hệ Mới (2026):
 * - Chat Area: Phản hồi tự nhiên, AI Avatar phát sáng, Typing animation dấu 3 chấm nhảy múa
 * - Gợi ý prompt chuẩn: "Tìm sách cho sinh viên IT", "Sách học Java từ cơ bản", "Sách dưới 200k"
 * - Recommendation Result: Thẻ sách Netflix-Style (Bìa 3:4 lớn, % match, lý do AI, reviews, nút thêm giỏ)
 * - AI Insight Box: Phân tích sâu chân dung người đọc và lời khuyên hành động
 * - Hiệu ứng mượt mà (smooth animation): Xuất hiện so le, hover nâng nổi, loading skeleton
 * - Phong cách Modern SaaS chuẩn chỉnh
 */
export function AiAssistantPage({
  variant = 'page',
  initialPrompt,
}: {
  /** Dạng hiển thị: trang đầy đủ (route /ai) hay nhúng trong bong bóng chat. */
  variant?: 'page' | 'embed'
  /** Câu hỏi tự gửi ngay khi mở (mở nhanh từ CTA/banner trên trang chủ, kho sách). */
  initialPrompt?: string
} = {}) {
  const { user, isAuthenticated } = useAuth()
  const sessionsKey = sessionsStorageKey(user?.id)
  const activeKey = activeSessionStorageKey(user?.id)

  const [sessions, setSessions] = useState<ChatSession[]>(() => {
    const saved = loadSessionsFromStorage(sessionsKey)
    if (saved.length > 0) return saved
    const initial = createNewSession()
    saveSessionsToStorage(sessionsKey, [initial])
    return [initial]
  })

  const [activeSessionId, setActiveSessionId] = useState<string>(() => {
    const activeId = localStorage.getItem(activeKey)
    const saved = loadSessionsFromStorage(sessionsKey)
    if (activeId && saved.some((s) => s.id === activeId)) return activeId
    return saved[0]?.id ?? ''
  })

  const [searchParams, setSearchParams] = useSearchParams()
  const [sidebarOpen, setSidebarOpen] = useState(true)
  const [mobileHistoryOpen, setMobileHistoryOpen] = useState(false)
  const [query, setQuery] = useState('')
  const [syncing, setSyncing] = useState(true)
  const [addingBookId, setAddingBookId] = useState<string | null>(null)
  // Ảnh/file đính kèm chờ gửi (được phân tích thành text trước khi submit).
  const [pendingAttachments, setPendingAttachments] = useState<PendingAttachment[]>([])
  const fileInputRef = useRef<HTMLInputElement>(null)

  // Inline editing states
  const [editingTurnId, setEditingTurnId] = useState<string | null>(null)
  const [editingQueryText, setEditingQueryText] = useState('')

  // Rename session states
  const [renamingSessionId, setRenamingSessionId] = useState<string | null>(null)
  const [renamingTitle, setRenamingTitle] = useState('')

  // Clear all confirm dialog
  const [clearAllConfirmOpen, setClearAllConfirmOpen] = useState(false)

  // Copy feedback state
  const [copiedId, setCopiedId] = useState<string | null>(null)

  const scrollContainerRef = useRef<HTMLDivElement>(null)
  const [stickToBottom, setStickToBottom] = useState(true)
  const toast = useToast()
  const queryClient = useQueryClient()

  // Ensure active session exists
  const activeSession =
    sessions.find((s) => s.id === activeSessionId) || sessions[0] || createNewSession()

  // Sync activeSessionId to storage
  useEffect(() => {
    if (activeSession?.id) {
      localStorage.setItem(activeKey, activeSession.id)
    }
  }, [activeSession?.id, activeKey])

  const inputRef = useRef<HTMLInputElement>(null)

  // Tự động focus ô nhập liệu khi chuyển phiên hoặc tạo chat mới
  useEffect(() => {
    inputRef.current?.focus()
  }, [activeSessionId])

  // Auto-scroll chỉ khi người dùng đang ở gần cuối
  const handleScroll = () => {
    const el = scrollContainerRef.current
    if (!el) return
    const distanceFromBottom = el.scrollHeight - el.scrollTop - el.clientHeight
    setStickToBottom(distanceFromBottom < 140)
  }

  useEffect(() => {
    if (!stickToBottom) return
    scrollContainerRef.current?.scrollTo({
      top: scrollContainerRef.current.scrollHeight,
      behavior: 'smooth',
    })
  }, [activeSession?.turns, stickToBottom])

  const updateSessions = (updated: ChatSession[]) => {
    setSessions(updated)
    saveSessionsToStorage(sessionsKey, updated)
  }

  const updateSessionById = useCallback(
    (sessionId: string, updater: (prev: ChatSession) => ChatSession) => {
      setSessions((prev) => {
        const next = prev.map((s) => (s.id === sessionId ? updater(s) : s))
        saveSessionsToStorage(sessionsKey, next)
        return next
      })
    },
    [sessionsKey],
  )

  /** Merge hội thoại ADVISOR từ server (chỉ của tài khoản đang đăng nhập). */
  useEffect(() => {
    let cancelled = false
    aiApi
      .conversations({ page: 1, size: 100 })
      .then((page) => {
        if (cancelled) return
        const serverAdvisor = (page.items ?? []).filter((c) => c.kind === 'ADVISOR')
        setSessions((prev) => {
          const linkedIds = new Set(
            prev.map((s) => s.conversationId).filter((x): x is string => Boolean(x)),
          )
          const merged = [...prev]
          let changed = false
          for (const conv of serverAdvisor) {
            if (linkedIds.has(conv.id)) continue
            merged.push({
              id: `srv-${conv.id}`,
              title: conv.title?.trim() || 'Tư vấn sách',
              createdAt: conv.createdAt ? Date.parse(conv.createdAt) : Date.now(),
              updatedAt: conv.updatedAt ? Date.parse(conv.updatedAt) : Date.now(),
              turns: [],
              conversationId: conv.id,
            })
            linkedIds.add(conv.id)
            changed = true
          }
          if (!changed) return prev
          merged.sort((a, b) => b.updatedAt - a.updatedAt)
          saveSessionsToStorage(sessionsKey, merged)
          return merged
        })
      })
      .catch(() => undefined)
      .finally(() => {
        if (!cancelled) setSyncing(false)
      })
    return () => {
      cancelled = true
    }
  }, [sessionsKey])

  // Dọn khóa cũ đã dùng chung cho mọi tài khoản (trước v3) để không còn lịch sử "nhầm" giữa tài khoản.
  useEffect(() => {
    localStorage.removeItem(LEGACY_STORAGE_KEY)
    localStorage.removeItem(LEGACY_ACTIVE_SESSION_KEY)
  }, [])

  const loadServerTurns = useCallback(
    async (session: ChatSession): Promise<void> => {
      if (!session.conversationId) return
      try {
        const detail = await aiApi.conversation(session.conversationId)
        const turns = turnsFromDetail(detail)
        if (turns.length === 0) return
        updateSessionById(session.id, (prev) => ({
          ...prev,
          turns,
          updatedAt: Date.now(),
        }))
      } catch {
        // keep local state
      }
    },
    [updateSessionById],
  )

  const mutation = useMutation({
    mutationFn: async (vars: {
      id: string
      query: string
      sessionId: string
      conversationId: string | null
      attachments?: AiAttachmentPart[]
    }) => {
      const sessionTurns =
        sessions.find((s) => s.id === vars.sessionId)?.turns.filter((t) => t.id !== vars.id) ?? []
      return streamAdvise(
        {
          query: vars.query,
          conversationId: vars.conversationId ?? activeSession.conversationId,
          attachments: vars.attachments,
          // Ngữ cảnh đa lượt client-side: chủ yếu cho khách vãng lai (không có
          // hội thoại server); backend vẫn ưu tiên history server khi có.
          history: buildChatHistory(sessionTurns),
        },
        (event) => {
          if (event.type === 'conn' || event.type === 'stage') {
            const label =
              event.type === 'conn'
                ? 'Đang kết nối Novera AI Engine…'
                : STAGE_LABELS[event.stage] ?? event.stage
            updateSessionById(vars.sessionId, (prev) => ({
              ...prev,
              turns: prev.turns.map((t) => (t.id === vars.id ? { ...t, streaming: label } : t)),
            }))
          } else if (event.type === 'token') {
            // Chữ hiện dần từ LLM: nối vào streamText của lượt đang chờ (bản xem trước).
            const piece = event.text
            if (piece) {
              updateSessionById(vars.sessionId, (prev) => ({
                ...prev,
                turns: prev.turns.map((t) =>
                  t.id === vars.id ? { ...t, streamText: (t.streamText ?? '') + piece } : t,
                ),
              }))
            }
          }
        },
      )
    },
    onSuccess: async (response, vars) => {
      updateSessionById(vars.sessionId, (prev) => {
        const nextTurns = prev.turns.map((t) =>
          t.id === vars.id ? { ...t, response, streaming: null, streamText: null } : t,
        )
        const convId = response.meta?.conversationId || prev.conversationId
        return {
          ...prev,
          turns: nextTurns,
          conversationId: convId,
          updatedAt: Date.now(),
        }
      })
      // Đánh dấu messageId của lượt vừa lưu để bật bình chọn thumbs (1 GET, không tốn LLM).
      const convId = response.meta?.conversationId
      if (convId) {
        try {
          const detail = await aiApi.conversation(convId)
          const assistantMessages = (detail.messages ?? []).filter((m) => m.role === 'ASSISTANT')
          const last = assistantMessages[assistantMessages.length - 1]
          if (last) {
            updateSessionById(vars.sessionId, (prev) => ({
              ...prev,
              turns: prev.turns.map((t) =>
                t.id === vars.id ? { ...t, messageId: last.id, feedback: null } : t,
              ),
            }))
          }
        } catch {
          // giữ nguyên lượt (chỉ thiếu messageId → thumbs tạm ẩn)
        }
      }
    },
    onError: (error, vars) => {
      updateSessionById(vars.sessionId, (prev) => ({
        ...prev,
        turns: prev.turns.map((t) =>
          t.id === vars.id ? { ...t, error: errorMessage(error), streaming: null, streamText: null } : t,
        ),
      }))
    },
  })

  // Thumbs up/down cho câu trả lời AI (toggle; lưu server, không tốn LLM).
  const feedbackMutation = useMutation({
    mutationFn: (vars: { messageId: string; feedback: 'LIKE' | 'DISLIKE' | null }) =>
      aiApi.setFeedback(vars.messageId, vars.feedback),
    onMutate: (vars) => {
      const before = new Map<string, 'LIKE' | 'DISLIKE' | null>()
      activeSession.turns.forEach((t) => {
        if (t.messageId === vars.messageId) before.set(t.id, t.feedback ?? null)
      })
      updateSessionById(activeSession.id, (prev) => ({
        ...prev,
        turns: prev.turns.map((t) => {
          if (t.messageId !== vars.messageId) return t
          return { ...t, feedback: t.feedback === vars.feedback ? null : vars.feedback }
        }),
      }))
      return before
    },
    onError: (error, vars, before) => {
      updateSessionById(activeSession.id, (prev) => ({
        ...prev,
        turns: prev.turns.map((t) =>
          t.messageId === vars.messageId && before?.has(t.id)
            ? { ...t, feedback: (before.get(t.id) ?? null) }
            : t,
        ),
      }))
      toast.error('Không lưu được đánh giá câu trả lời', errorMessage(error))
    },
  })

  // Thêm sách vào giỏ nhanh
  const handleAddToCart = async (book: BookListResponse, e: React.MouseEvent) => {
    e.preventDefault()
    e.stopPropagation()
    // Khách vãng lai: thêm vào giỏ localStorage, không cần tài khoản.
    if (!isAuthenticated) {
      guestCartStore.add(book, 1)
      toast.success(`Đã thêm "${book.title}" vào giỏ hàng`)
      window.dispatchEvent(new CustomEvent('open-cart-drawer'))
      return
    }
    try {
      setAddingBookId(book.id)
      await cartApi.add({ bookId: book.id, quantity: 1 })
      toast.success(`Đã thêm "${book.title}" vào giỏ hàng`)
      void queryClient.invalidateQueries({ queryKey: queryKeys.cart })
    } catch (err) {
      toast.error('Không thể thêm vào giỏ', errorMessage(err))
    } finally {
      setAddingBookId(null)
    }
  }

  // Submit câu hỏi mới (gửi kèm ảnh/file đã phân tích nếu có)
  const submitPrompt = (promptText: string, priorAttachments?: AiAttachmentPart[]) => {
    const trimmed = promptText.trim()
    if (!trimmed || mutation.isPending) return

    if (!priorAttachments && pendingAttachments.some((a) => a.status === 'analyzing')) {
      toast.toast({ title: 'Đang phân tích ảnh/file, vui lòng đợi giây lát…' })
      return
    }

    const parts: AiAttachmentPart[] =
      priorAttachments ??
      pendingAttachments
        .filter((a) => a.status === 'ready' && a.content.trim())
        .map(({ name, mimeType, content }) => ({ name, mimeType, content }))

    const id = crypto.randomUUID()
    const isFirstMessage = activeSession.turns.length === 0
    const sessionId = activeSession.id
    const conversationId = activeSession.conversationId

    updateSessionById(sessionId, (prev) => ({
      ...prev,
      title: isFirstMessage ? trimmed.slice(0, 36) + (trimmed.length > 36 ? '…' : '') : prev.title,
      turns: [
        ...prev.turns,
        {
          id,
          query: trimmed,
          response: null,
          error: null,
          streaming: 'Đang kết nối Novera AI Engine…',
          streamText: null,
          attachments: parts.length > 0 ? parts : undefined,
        },
      ],
      updatedAt: Date.now(),
    }))

    setQuery('')
    setPendingAttachments([])
    mutation.mutate({ id, query: trimmed, sessionId, conversationId, attachments: parts })
  }

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault()
    submitPrompt(query)
  }

  const handleVoiceTranscript = (text: string) => setQuery(text)

  // Thêm ảnh/file đính kèm: phân tích qua backend rồi cập nhật trạng thái chip.
  const handleFilesSelected = (files: FileList | null) => {
    if (!files || files.length === 0) return
    // Đính kèm cần đăng nhập (backend yêu cầu quyền ai:use) — khách vãng lai chỉ chat.
    if (!isAuthenticated) {
      toast.toast({
        title: 'Vui lòng đăng nhập để đính kèm ảnh hoặc file.',
        description: 'Tính năng đọc ảnh/tài liệu chỉ dành cho tài khoản đã đăng nhập.',
      })
      if (fileInputRef.current) fileInputRef.current.value = ''
      return
    }
    const totalAfter = pendingAttachments.length + files.length
    if (totalAfter > MAX_ATTACHMENTS) {
      toast.error(`Tối đa ${MAX_ATTACHMENTS} file/ảnh đính kèm cho một câu hỏi.`)
      return
    }
    const incoming = Array.from(files)
    incoming.forEach((file) => {
      const id = crypto.randomUUID()
      setPendingAttachments((prev) => [
        ...prev,
        { id, name: file.name, mimeType: file.type || '', status: 'analyzing', content: '' },
      ])
      aiApi
        .analyzeAttachment(file)
        .then((res) => {
          if (!res.content.trim()) throw new Error(res.note ?? 'Không trích xuất được nội dung file này.')
          return res
        })
        .then((res) => {
          setPendingAttachments((prev) =>
            prev.map((a) =>
              a.id === id ? { ...a, mimeType: res.mimeType, status: 'ready', content: res.content, note: res.note } : a,
            ),
          )
        })
        .catch((err) => {
          setPendingAttachments((prev) =>
            prev.map((a) => (a.id === id ? { ...a, status: 'failed', content: '', note: errorMessage(err) } : a)),
          )
        })
    })
    if (fileInputRef.current) fileInputRef.current.value = ''
  }

  const removePendingAttachment = (id: string) => {
    setPendingAttachments((prev) => prev.filter((a) => a.id !== id))
  }

  // Tự động gửi câu hỏi khi điều hướng tới từ banner hoặc prompt URL (?prompt=...)
  const promptFromUrlHandled = useRef(false)
  useEffect(() => {
    if (promptFromUrlHandled.current) return
    const p = searchParams.get('prompt')
    if (p && p.trim()) {
      promptFromUrlHandled.current = true
      submitPrompt(p.trim())
      const nextParams = new URLSearchParams(searchParams)
      nextParams.delete('prompt')
      setSearchParams(nextParams, { replace: true })
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [searchParams, setSearchParams])

  // Tự động gửi prompt truyền thẳng vào component (bong bóng chat mở từ CTA
  // trên trang chủ / kho sách — không đi qua URL ?prompt=...).
  const initialPromptHandled = useRef(false)
  useEffect(() => {
    if (initialPromptHandled.current || !initialPrompt?.trim()) return
    initialPromptHandled.current = true
    submitPrompt(initialPrompt.trim())
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [initialPrompt])

  const handleCreateNewChat = () => {
    const newSession = createNewSession()
    const nextSessions = [newSession, ...sessions]
    updateSessions(nextSessions)
    setActiveSessionId(newSession.id)
    setMobileHistoryOpen(false)
    toast.success('Đã tạo cuộc trò chuyện mới')
  }

  const handleSelectSession = (id: string) => {
    const session = sessions.find((s) => s.id === id)
    setActiveSessionId(id)
    setMobileHistoryOpen(false)
    setEditingTurnId(null)
    if (session?.conversationId && session.turns.length === 0) {
      void loadServerTurns(session)
    }
  }

  useEffect(() => {
    if (activeSession?.conversationId && activeSession.turns.length === 0) {
      void loadServerTurns(activeSession)
    }
  }, [activeSession, loadServerTurns])

  const handleDeleteSession = async (id: string, e?: React.MouseEvent) => {
    e?.stopPropagation()
    const targetSession = sessions.find((s) => s.id === id)
    const serverConvId =
      targetSession?.conversationId ?? (id.startsWith('srv-') ? id.replace('srv-', '') : null)
    if (serverConvId) {
      try {
        await aiApi.deleteConversation(serverConvId)
        queryClient.invalidateQueries({ queryKey: ['ai', 'conversations'] })
      } catch (err) {
        toast.error('Không thể xoá cuộc trò chuyện trên máy chủ', errorMessage(err))
        return
      }
    }
    const nextSessions = sessions.filter((s) => s.id !== id)
    if (nextSessions.length === 0) {
      const fresh = createNewSession()
      updateSessions([fresh])
      setActiveSessionId(fresh.id)
    } else {
      updateSessions(nextSessions)
      if (activeSessionId === id) {
        setActiveSessionId(nextSessions[0].id)
      }
    }
    toast.success('Đã xoá cuộc trò chuyện')
  }

  const handleSaveRenameSession = (id: string, e?: React.MouseEvent | React.FormEvent) => {
    e?.stopPropagation()
    e?.preventDefault()
    if (!renamingTitle.trim()) {
      setRenamingSessionId(null)
      return
    }
    updateSessions(
      sessions.map((s) => (s.id === id ? { ...s, title: renamingTitle.trim() } : s)),
    )
    setRenamingSessionId(null)
    toast.success('Đã cập nhật tên cuộc trò chuyện')
  }

  const handleDeleteTurn = (turnId: string) => {
    updateSessionById(activeSession.id, (prev) => ({
      ...prev,
      turns: prev.turns.filter((t) => t.id !== turnId),
    }))
    toast.success('Đã xoá tin nhắn khỏi lịch sử')
  }

  const handleStartEditTurn = (turn: ChatTurn) => {
    setEditingTurnId(turn.id)
    setEditingQueryText(turn.query)
  }

  const handleSaveEditTurn = (turnId: string) => {
    const trimmed = editingQueryText.trim()
    if (!trimmed) return

    const target = activeSession.turns.find((t) => t.id === turnId)
    const parts = target?.attachments?.filter((a) => a.content.trim()) ?? undefined

    updateSessionById(activeSession.id, (prev) => ({
      ...prev,
      turns: prev.turns.map((t) =>
        t.id === turnId
          ? { ...t, query: trimmed, response: null, error: null, streaming: 'Đang kết nối Novera AI Engine…', streamText: null, attachments: parts }
          : t,
      ),
    }))

    setEditingTurnId(null)
    toast.toast({ title: 'Đang tạo lại câu trả lời mới…' })
    mutation.mutate({
      id: turnId,
      query: trimmed,
      sessionId: activeSession.id,
      conversationId: activeSession.conversationId,
      attachments: parts,
    })
  }

  const handleConfirmClearAll = async () => {
    try {
      await aiApi.clearConversations()
    } catch (err) {
      toast.error('Không thể xoá toàn bộ lịch sử trên máy chủ', errorMessage(err))
      return
    }
    queryClient.invalidateQueries({ queryKey: ['ai', 'conversations'] })
    const fresh = createNewSession()
    updateSessions([fresh])
    setActiveSessionId(fresh.id)
    setClearAllConfirmOpen(false)
    toast.success('Đã xoá toàn bộ lịch sử trò chuyện')
  }

  const handleCopy = (text: string, id: string) => {
    navigator.clipboard.writeText(text).then(() => {
      setCopiedId(id)
      setTimeout(() => setCopiedId(null), 2000)
    })
  }

  const handleFeedback = (turn: ChatTurn, feedback: 'LIKE' | 'DISLIKE') => {
    if (!turn.messageId) return
    const busy =
      feedbackMutation.isPending && feedbackMutation.variables?.messageId === turn.messageId
    if (busy) return
    feedbackMutation.mutate({ messageId: turn.messageId, feedback })
  }

  // Sidebar nội dung (Dùng chung Desktop & Mobile Drawer)
  const renderSidebarContent = () => (
    <div className="flex h-full flex-col justify-between p-3.5 space-y-3">
      <div className="space-y-2">
        <Button
          type="button"
          onClick={handleCreateNewChat}
          className="w-full justify-start rounded-xl font-bold gap-2 shadow-xs bg-[#3155E8] hover:bg-[#2845c4] text-white"
        >
          <Plus className="h-4 w-4" />
          <span>Tư vấn sách mới</span>
        </Button>
      </div>

      <div className="flex-1 overflow-y-auto space-y-1 pr-1 text-xs">
        <div className="px-2 py-1 font-bold text-[11px] uppercase tracking-wider text-muted-foreground flex items-center justify-between">
          <span>Hội thoại ({sessions.length})</span>
          {syncing && (
            <span className="inline-flex items-center gap-1 text-[10px] font-semibold normal-case tracking-normal text-[#3155E8]">
              <CloudUpload className="h-3 w-3 animate-pulse" /> Đồng bộ…
            </span>
          )}
        </div>

        {sessions.map((session) => {
          const isActive = session.id === activeSession.id
          const isRenaming = renamingSessionId === session.id

          return (
            <div
              key={session.id}
              onClick={() => !isRenaming && handleSelectSession(session.id)}
              className={`group relative flex items-center justify-between rounded-xl px-3 py-2.5 transition-all cursor-pointer ${
                isActive
                  ? 'bg-[#3155E8]/10 text-[#3155E8] font-bold shadow-2xs border border-[#3155E8]/20'
                  : 'text-muted-foreground hover:bg-muted/70 hover:text-foreground'
              }`}
            >
              {isRenaming ? (
                <div
                  className="flex items-center gap-1 w-full"
                  onClick={(e) => e.stopPropagation()}
                >
                  <input
                    type="text"
                    value={renamingTitle}
                    onChange={(e) => setRenamingTitle(e.target.value)}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter') handleSaveRenameSession(session.id, e)
                      if (e.key === 'Escape') setRenamingSessionId(null)
                    }}
                    autoFocus
                    className="w-full bg-background border rounded px-1.5 py-0.5 text-xs text-foreground focus:outline-none focus:ring-1 focus:ring-[#3155E8]"
                  />
                  <button
                    type="button"
                    onClick={(e) => handleSaveRenameSession(session.id, e)}
                    className="p-1 text-emerald-600 hover:text-emerald-700"
                    title="Lưu"
                  >
                    <Check className="h-3.5 w-3.5" />
                  </button>
                  <button
                    type="button"
                    onClick={() => setRenamingSessionId(null)}
                    className="p-1 text-muted-foreground hover:text-foreground"
                    title="Huỷ"
                  >
                    <X className="h-3.5 w-3.5" />
                  </button>
                </div>
              ) : (
                <>
                  <div className="flex items-center gap-2 min-w-0 flex-1">
                    <MessageSquare className="h-3.5 w-3.5 shrink-0 opacity-70" />
                    <span className="truncate text-xs">{session.title}</span>
                  </div>

                  <div className="flex items-center gap-1 opacity-0 group-hover:opacity-100 transition-opacity shrink-0">
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation()
                        setRenamingSessionId(session.id)
                        setRenamingTitle(session.title)
                      }}
                      className="p-1 hover:text-foreground text-muted-foreground rounded hover:bg-background/80"
                      title="Đổi tên"
                    >
                      <Pencil className="h-3 w-3" />
                    </button>
                    <button
                      type="button"
                      onClick={(e) => handleDeleteSession(session.id, e)}
                      className="p-1 hover:text-destructive text-muted-foreground rounded hover:bg-background/80"
                      title="Xoá cuộc trò chuyện"
                    >
                      <Trash2 className="h-3 w-3" />
                    </button>
                  </div>
                </>
              )}
            </div>
          )
        })}
      </div>

      <div className="pt-2 border-t border-border/60">
        <Button
          type="button"
          variant="ghost"
          size="sm"
          onClick={() => setClearAllConfirmOpen(true)}
          className="w-full justify-start text-xs text-muted-foreground hover:text-destructive hover:bg-destructive/10 rounded-lg gap-2"
        >
          <Trash2 className="h-3.5 w-3.5" />
          <span>Xoá toàn bộ lịch sử</span>
        </Button>
      </div>
    </div>
  )

  return (
    <div
      className={
        variant === 'embed'
          ? 'flex h-full min-h-0 w-full flex-col overflow-hidden'
          : 'mx-auto max-w-6xl flex flex-col h-[calc(100dvh-12rem)] md:h-[calc(100vh-7rem)] overflow-hidden'
      }
    >
      {/* Container chung 2 cột SaaS Style */}
      <div className="rounded-2xl border border-border/80 bg-card shadow-sm flex flex-1 overflow-hidden min-h-0">
        {/* Desktop Sidebar */}
        {sidebarOpen && (
          <aside className="hidden md:flex w-72 border-r bg-muted/20 shrink-0 flex-col transition-all duration-300">
            {renderSidebarContent()}
          </aside>
        )}

        {/* Mobile History Drawer */}
        {mobileHistoryOpen && (
          <div className="fixed inset-0 z-50 md:hidden">
            <div
              className="fixed inset-0 bg-black/60 backdrop-blur-xs animate-in fade-in"
              onClick={() => setMobileHistoryOpen(false)}
            />
            <div className="fixed inset-y-0 left-0 w-4/5 max-w-xs bg-card p-0 shadow-2xl flex flex-col z-10 animate-in slide-in-from-left duration-250">
              <div className="flex items-center justify-between p-4 border-b">
                <span className="font-bold text-sm flex items-center gap-2">
                  <MessageSquare className="h-4 w-4 text-[#3155E8]" /> Lịch sử tư vấn
                </span>
                <Button
                  variant="ghost"
                  size="icon"
                  className="h-8 w-8 rounded-lg"
                  onClick={() => setMobileHistoryOpen(false)}
                >
                  <X className="h-4 w-4" />
                </Button>
              </div>
              <div className="flex-1 overflow-hidden">{renderSidebarContent()}</div>
            </div>
          </div>
        )}

        {/* Main Assistant Chat Canvas */}
        <div className="flex-1 flex flex-col min-w-0 overflow-hidden bg-background">
          {/* Header */}
          <div className="h-14 px-4 sm:px-6 border-b shrink-0 flex items-center justify-between bg-muted/15 gap-2">
            <div className="flex items-center gap-2 min-w-0">
              <Button
                variant="ghost"
                size="icon"
                onClick={() => setSidebarOpen(!sidebarOpen)}
                className="hidden md:flex h-8 w-8 text-muted-foreground hover:text-foreground rounded-lg"
                title={sidebarOpen ? 'Thu gọn lịch sử' : 'Mở rộng lịch sử'}
              >
                {sidebarOpen ? <PanelLeftClose className="h-4 w-4" /> : <PanelLeft className="h-4 w-4" />}
              </Button>

              <Button
                variant="ghost"
                size="icon"
                onClick={() => setMobileHistoryOpen(true)}
                className="md:hidden h-8 w-8 text-muted-foreground hover:text-foreground rounded-lg"
                title="Lịch sử trò chuyện"
              >
                <MessageSquare className="h-4 w-4" />
              </Button>

              {/* Title & AI Avatar Header */}
              <div className="flex items-center gap-2 min-w-0">
                <AiAssistantAvatar size="sm" />
                <div className="min-w-0">
                  <h2 className="font-bold text-xs sm:text-sm text-foreground truncate max-w-[200px] sm:max-w-md">
                    {activeSession.title}
                  </h2>
                  <p className="text-[10px] text-muted-foreground truncate hidden sm:block">
                    Novera AI Shopping Assistant · Trợ lý mua sắm thông minh
                  </p>
                </div>
              </div>
            </div>

            <div className="flex items-center gap-1.5 shrink-0">
              <span className="hidden sm:inline-flex items-center gap-1 rounded-full bg-emerald-100 dark:bg-emerald-950 text-emerald-700 dark:text-emerald-300 text-[10px] font-bold px-2.5 py-0.5 border border-emerald-500/20">
                <span className="h-1.5 w-1.5 rounded-full bg-emerald-500 animate-pulse" />
                Semantic AI Active
              </span>

              <Button
                variant="outline"
                size="sm"
                onClick={handleCreateNewChat}
                className="h-8 px-2.5 text-xs rounded-lg gap-1 font-medium"
                title="Tạo phiên tư vấn mới"
              >
                <Plus className="h-3.5 w-3.5" />
                <span className="hidden sm:inline">Mới</span>
              </Button>
            </div>
          </div>

          {/* Scrollable Message List */}
          {/* Scrollable Message List */}
          <div
            ref={scrollContainerRef}
            onScroll={handleScroll}
            className="flex-1 overflow-y-auto p-3 sm:p-6 space-y-4 sm:space-y-6"
          >
            {activeSession.turns.length === 0 ? (
              <div className="h-full flex flex-col items-center justify-center text-center space-y-5 py-8 max-w-lg mx-auto">
                {/* AI Avatar lớn chào đón */}
                <AiAssistantAvatar size="lg" className="shadow-xl ring-4 ring-[#3155E8]/15 animate-float" />

                <div className="space-y-2">
                  <h3 className="font-extrabold text-lg sm:text-xl text-foreground">
                    {isAuthenticated && user?.fullName
                      ? `Chào ${user.fullName}! Tôi là Novera AI Shopping Assistant`
                      : 'Chào bạn! Tôi là Novera AI Shopping Assistant'}
                  </h3>
                  <p className="text-xs sm:text-sm text-muted-foreground leading-relaxed">
                    {isAuthenticated && user?.fullName
                      ? `Tôi đã sẵn sàng đồng hành cùng bạn. Hãy chia sẻ trình độ, ngân sách hoặc mục tiêu học tập, tôi sẽ phân tích và đề xuất danh mục sách phù hợp cho bạn.`
                      : `Tôi hiểu sâu sắc nội dung của thư viện sách. Hãy chia sẻ trình độ, ngân sách hoặc mục tiêu học tập, tôi sẽ phân tích và đề xuất danh mục sách phù hợp cho bạn.`}
                  </p>
                </div>

                {/* 3 Prompts Gợi Ý Chuẩn Theo Yêu Cầu */}
                <div className="pt-2 flex flex-col items-center gap-2.5 w-full">
                  <span className="text-xs font-bold text-foreground flex items-center gap-1.5">
                    <Zap className="h-3.5 w-3.5 text-amber-500" /> Chọn nhanh câu hỏi mẫu:
                  </span>
                  <div className="flex flex-wrap justify-center gap-2">
                    {SUGGESTED_PROMPTS.map((prompt) => (
                      <motion.button
                        key={prompt}
                        type="button"
                        whileHover={{ scale: 1.03 }}
                        whileTap={{ scale: 0.97 }}
                        onClick={() => submitPrompt(prompt)}
                        className="rounded-full border border-border/80 bg-card hover:bg-[#3155E8]/10 hover:border-[#3155E8]/40 hover:text-[#3155E8] px-3.5 py-1.5 sm:px-4 sm:py-2 text-xs font-semibold text-muted-foreground transition-all text-left shadow-2xs"
                      >
                        {prompt}
                      </motion.button>
                    ))}
                  </div>
                </div>
              </div>
            ) : (
              <div className="space-y-6 sm:space-y-8">
                {activeSession.turns.map((turn) => {
                  const isEditingThisTurn = editingTurnId === turn.id

                  return (
                    <div
                      key={turn.id}
                      className="space-y-3 sm:space-y-4 group animate-in fade-in slide-in-from-bottom-2 duration-300"
                    >
                      {/* USER MESSAGE BUBBLE */}
                      <div className="flex items-start justify-end gap-2 sm:gap-2.5">
                        {!isEditingThisTurn && (
                          <div className="flex items-center gap-1 opacity-0 group-hover:opacity-100 transition-opacity self-center">
                            <button
                              type="button"
                              onClick={() => handleStartEditTurn(turn)}
                              className="p-1.5 text-muted-foreground hover:text-foreground rounded-lg hover:bg-muted/80 transition-colors"
                              title="Chỉnh sửa câu hỏi"
                            >
                              <Pencil className="h-3.5 w-3.5" />
                            </button>
                            <button
                              type="button"
                              onClick={() => handleDeleteTurn(turn.id)}
                              className="p-1.5 text-muted-foreground hover:text-destructive rounded-lg hover:bg-destructive/10 transition-colors"
                              title="Xoá lượt này"
                            >
                              <Trash2 className="h-3.5 w-3.5" />
                            </button>
                          </div>
                        )}

                        {isEditingThisTurn ? (
                          <div className="w-full max-w-xl space-y-2 rounded-2xl bg-card border border-border/80 p-3 shadow-md">
                            <textarea
                              value={editingQueryText}
                              onChange={(e) => setEditingQueryText(e.target.value)}
                              rows={2}
                              className="w-full bg-background border rounded-xl p-2.5 text-sm text-foreground focus:outline-none focus:ring-2 focus:ring-[#3155E8]"
                            />
                            <div className="flex justify-end gap-2">
                              <Button
                                size="sm"
                                variant="ghost"
                                onClick={() => setEditingTurnId(null)}
                                className="h-7 px-2.5 text-xs rounded-lg"
                              >
                                Huỷ
                              </Button>
                              <Button
                                size="sm"
                                onClick={() => handleSaveEditTurn(turn.id)}
                                disabled={!editingQueryText.trim() || mutation.isPending}
                                className="h-7 px-3 text-xs rounded-lg font-bold bg-[#3155E8] text-white gap-1"
                              >
                                <Check className="h-3 w-3" /> Lưu & Hỏi lại
                              </Button>
                            </div>
                          </div>
                        ) : (
                          <div className="max-w-xl rounded-2xl rounded-tr-xs bg-[#3155E8] px-3.5 py-2 sm:px-4 sm:py-2.5 text-xs sm:text-sm text-white shadow-md leading-relaxed font-medium">
                            {turn.attachments && turn.attachments.length > 0 && (
                              <div className="mb-1.5 flex flex-wrap gap-1.5">
                                {turn.attachments.map((att, i) => (
                                  <span
                                    key={i}
                                    className="inline-flex items-center gap-1 rounded-md bg-white/20 px-1.5 py-0.5 text-[11px] font-semibold"
                                    title={att.name}
                                  >
                                    {isImageMime(att.mimeType) ? (
                                      <ImageIcon className="h-3 w-3" />
                                    ) : (
                                      <FileText className="h-3 w-3" />
                                    )}
                                    <span className="max-w-[140px] truncate">{att.name}</span>
                                  </span>
                                ))}
                              </div>
                            )}
                            {turn.query}
                          </div>
                        )}

                        {/* User Avatar */}
                        <UserAvatar
                          name={user?.fullName || 'Bạn'}
                          avatarUrl={user?.avatarUrl}
                          size="sm"
                          className="h-8 w-8 sm:h-9 sm:w-9 shrink-0 shadow-2xs"
                        />
                      </div>

                      {/* AI ASSISTANT RESPONSE BLOCK */}
                      <div className="flex items-start gap-2 sm:gap-3">
                        {/* AI Avatar */}
                        <AiAssistantAvatar size="md" className="mt-0.5" />

                        <div className="flex-1 space-y-3 sm:space-y-4 min-w-0">
                          {turn.error ? (
                            <div className="space-y-2">
                              <Alert variant="destructive" title="Lỗi kết nối AI">
                                {turn.error}
                              </Alert>
                              <Button
                                size="sm"
                                variant="outline"
                                onClick={() => submitPrompt(turn.query, turn.attachments)}
                                disabled={mutation.isPending}
                                className="h-7 text-xs rounded-lg gap-1.5 font-medium hover:bg-muted"
                              >
                                <RefreshCw className="h-3 w-3" /> Thử lại câu hỏi này
                              </Button>
                            </div>
                          ) : turn.response ? (
                            <>
                              <AiAnswerBlock
                                response={turn.response}
                                userQuery={turn.query}
                                onAddToCart={handleAddToCart}
                                addingBookId={addingBookId}
                              />

                              {/* AI Response Tools: Sao chép & Xoá */}
                              <div className="flex items-center gap-2 pt-1 text-xs text-muted-foreground">
                                <button
                                  type="button"
                                  onClick={() => handleCopy(turn.response?.message ?? '', turn.id)}
                                  className="inline-flex items-center gap-1 rounded-md px-2 py-1 hover:bg-muted hover:text-foreground transition-colors"
                                  title="Sao chép nội dung câu trả lời"
                                >
                                  {copiedId === turn.id ? (
                                    <Check className="h-3.5 w-3.5 text-emerald-600" />
                                  ) : (
                                    <Copy className="h-3.5 w-3.5" />
                                  )}
                                  <span>{copiedId === turn.id ? 'Đã sao chép' : 'Sao chép câu trả lời'}</span>
                                </button>

                                {turn.messageId && (
                                  <span className="inline-flex items-center gap-0.5 rounded-md border border-border/70 px-1 py-0.5">
                                    <button
                                      type="button"
                                      onClick={() => handleFeedback(turn, 'LIKE')}
                                      aria-pressed={turn.feedback === 'LIKE'}
                                      disabled={feedbackMutation.isPending && feedbackMutation.variables?.messageId === turn.messageId}
                                      title="Câu trả lời hữu ích"
                                      className={cn(
                                        'inline-flex items-center gap-1 rounded px-1.5 py-1 transition-colors',
                                        turn.feedback === 'LIKE'
                                          ? 'text-emerald-600 dark:text-emerald-400'
                                          : 'hover:bg-muted hover:text-foreground',
                                      )}
                                    >
                                      <ThumbsUp
                                        className={cn('h-3.5 w-3.5', turn.feedback === 'LIKE' && 'fill-current')}
                                      />
                                    </button>
                                    <button
                                      type="button"
                                      onClick={() => handleFeedback(turn, 'DISLIKE')}
                                      aria-pressed={turn.feedback === 'DISLIKE'}
                                      disabled={feedbackMutation.isPending && feedbackMutation.variables?.messageId === turn.messageId}
                                      title="Câu trả lời chưa đúng ý"
                                      className={cn(
                                        'inline-flex items-center gap-1 rounded px-1.5 py-1 transition-colors',
                                        turn.feedback === 'DISLIKE'
                                          ? 'text-destructive'
                                          : 'hover:bg-muted hover:text-foreground',
                                      )}
                                    >
                                      <ThumbsDown
                                        className={cn('h-3.5 w-3.5', turn.feedback === 'DISLIKE' && 'fill-current')}
                                      />
                                    </button>
                                  </span>
                                )}

                                <button
                                  type="button"
                                  onClick={() => handleDeleteTurn(turn.id)}
                                  className="inline-flex items-center gap-1 rounded-md px-2 py-1 hover:bg-destructive/10 hover:text-destructive transition-colors"
                                  title="Xoá lượt này"
                                >
                                  <Trash2 className="h-3.5 w-3.5" />
                                  <span>Xoá</span>
                                </button>
                              </div>
                            </>
                          ) : turn.streamText ? (
                            /* Chữ hiện dần từ LLM trước khi có phản hồi đầy đủ */
                            <AiStreamingAnswer text={turn.streamText} statusText={turn.streaming} />
                          ) : (
                            /* Typing Animation & Loading Skeleton khi đang chờ */
                            <AiChatTypingIndicator statusText={turn.streaming} />
                          )}
                        </div>
                      </div>
                    </div>
                  )
                })}
              </div>
            )}
          </div>

          {/* Composer Sticky ở đáy */}
          <div className="shrink-0 border-t border-border/80 bg-background/95 backdrop-blur-md p-3 sm:p-4">

            {/* Chips gợi ý câu hỏi nhanh (khi đã có hội thoại) */}
            {activeSession.turns.length > 0 && (
              <div className="mb-2 flex items-center gap-1.5 overflow-x-auto scrollbar-none">
                <span className="flex shrink-0 items-center gap-1 text-[11px] font-bold text-muted-foreground">
                  <Zap className="h-3 w-3 text-amber-500" /> Gợi ý:
                </span>
                {SUGGESTED_PROMPTS.slice(0, 4).map((prompt) => (
                  <motion.button
                    key={prompt}
                    type="button"
                    whileTap={{ scale: 0.96 }}
                    onClick={() => submitPrompt(prompt)}
                    disabled={mutation.isPending}
                    className="shrink-0 rounded-full border border-border/80 bg-card px-3 py-1 text-[11px] font-medium text-muted-foreground transition-colors hover:bg-[#3155E8]/10 hover:border-[#3155E8]/40 hover:text-[#3155E8]"
                  >
                    {prompt}
                  </motion.button>
                ))}
              </div>
            )}

            {/* Chips ảnh/file đang chờ phân tích */}
            {pendingAttachments.length > 0 && (
              <div className="mb-2 flex flex-wrap gap-1.5">
                {pendingAttachments.map((att) => (
                  <span
                    key={att.id}
                    className={`inline-flex items-center gap-1.5 rounded-lg border px-2 py-1 text-xs ${
                      att.status === 'failed'
                        ? 'border-destructive/40 bg-destructive/10 text-destructive'
                        : 'border-border/80 bg-muted/60 text-foreground'
                    }`}
                    title={att.note ?? att.name}
                  >
                    {att.status === 'analyzing' ? (
                      <Loader2 className="h-3 w-3 animate-spin" />
                    ) : isImageMime(att.mimeType) ? (
                      <ImageIcon className="h-3 w-3" />
                    ) : (
                      <FileText className="h-3 w-3" />
                    )}
                    <span className="max-w-[140px] truncate">{att.name}</span>
                    {att.status === 'ready' && <Check className="h-3 w-3 text-emerald-600" />}
                    {att.status === 'failed' && <span className="font-semibold">Lỗi</span>}
                    <button
                      type="button"
                      onClick={() => removePendingAttachment(att.id)}
                      className="text-muted-foreground hover:text-foreground transition-colors"
                      title="Gỡ file"
                    >
                      <X className="h-3 w-3" />
                    </button>
                  </span>
                ))}
              </div>
            )}

            {/* Input Composer */}
            <form onSubmit={handleSubmit} className="flex gap-2">
              <input
                ref={fileInputRef}
                type="file"
                accept={ATTACHMENT_ACCEPT}
                multiple
                className="hidden"
                onChange={(e) => handleFilesSelected(e.target.files)}
              />
              <Button
                type="button"
                variant="ghost"
                size="icon"
                disabled={!isAuthenticated || mutation.isPending || pendingAttachments.length >= MAX_ATTACHMENTS}
                onClick={() => fileInputRef.current?.click()}
                className="h-11 w-11 shrink-0 rounded-xl text-muted-foreground hover:text-[#3155E8] hover:bg-[#3155E8]/10"
                title={
                  isAuthenticated
                    ? 'Đính kèm ảnh hoặc file (Ảnh/PDF/TXT — AI phân tích nội dung)'
                    : 'Đăng nhập để đính kèm ảnh hoặc file'
                }
              >
                <Paperclip className="h-4 w-4" />
              </Button>
              <MicButton onTranscript={handleVoiceTranscript} className="rounded-xl h-11 w-11" title="Hỏi AI bằng giọng nói" />
              <Input
                ref={inputRef}
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                maxLength={500}
                placeholder="Nhập câu hỏi tìm sách (VD: Tìm sách cho sinh viên IT, sách Java, dưới 200k)..."
                disabled={mutation.isPending}
                className="h-11 rounded-xl bg-background border-border/80 text-sm shadow-2xs focus-visible:ring-[#3155E8]"
              />
              <Button
                type="submit"
                size="default"
                disabled={!query.trim() || mutation.isPending}
                loading={mutation.isPending}
                className="h-11 px-5 rounded-xl font-bold bg-[#3155E8] hover:bg-[#2845c4] text-white shrink-0 shadow-md shadow-[#3155E8]/20 transition-transform active:scale-95"
              >
                <Send className="h-4 w-4 mr-1 sm:mr-1.5" />
                <span className="hidden sm:inline">Hỏi AI</span>
              </Button>
            </form>
          </div>
        </div>
      </div>

      {/* Confirm dialog: Clear all history */}
      <ConfirmDialog
        open={clearAllConfirmOpen}
        onClose={() => setClearAllConfirmOpen(false)}
        title="Xoá toàn bộ lịch sử tư vấn?"
        description="Toàn bộ các phiên trao đổi trước đây của bạn với AI sẽ bị xoá khỏi bộ nhớ trình duyệt."
        confirmLabel="Xoá tất cả"
        destructive
        onConfirm={handleConfirmClearAll}
      />
    </div>
  )
}

/**
 * Hiển thị tin nhắn AI hỗ trợ định dạng trực quan:
 * - In đậm: **tên sách**, **tiêu chí**
 * - Inline code: `từ khoá`
 * - Danh sách gạch đầu dòng: - hoặc *
 * - Danh sách đánh số: 1. 2. 3.
 * - Phân đoạn văn bản mượt mà, chuẩn SaaS Assistant
 */
function FormattedChatMessage({ text }: { text: string }) {
  if (!text) return null

  const renderInline = (line: string) => {
    const parts = line.split(/(\*\*[^*]+\*\*|`[^`]+`)/g)
    return parts.map((part, i) => {
      if (part.startsWith('**') && part.endsWith('**')) {
        return (
          <strong key={i} className="font-bold text-foreground">
            {part.slice(2, -2)}
          </strong>
        )
      }
      if (part.startsWith('`') && part.endsWith('`')) {
        return (
          <code key={i} className="rounded bg-muted px-1.5 py-0.5 font-mono text-[11px] text-[#3155E8]">
            {part.slice(1, -1)}
          </code>
        )
      }
      return part
    })
  }

  const lines = text.split('\n')
  const blocks: React.ReactNode[] = []
  let currentList: { type: 'ul' | 'ol'; items: string[] } | null = null

  const flushList = () => {
    if (currentList) {
      if (currentList.type === 'ul') {
        blocks.push(
          <ul key={`ul-${blocks.length}`} className="my-1.5 space-y-1 pl-4 list-disc marker:text-[#3155E8]">
            {currentList.items.map((item, idx) => (
              <li key={idx} className="leading-relaxed">
                {renderInline(item)}
              </li>
            ))}
          </ul>
        )
      } else {
        blocks.push(
          <ol key={`ol-${blocks.length}`} className="my-1.5 space-y-1 pl-4 list-decimal marker:font-bold marker:text-[#3155E8]">
            {currentList.items.map((item, idx) => (
              <li key={idx} className="leading-relaxed">
                {renderInline(item)}
              </li>
            ))}
          </ol>
        )
      }
      currentList = null
    }
  }

  lines.forEach((line, idx) => {
    const trimmed = line.trim()
    if (!trimmed) {
      flushList()
      return
    }

    if (trimmed.startsWith('- ') || trimmed.startsWith('* ')) {
      const content = trimmed.slice(2).trim()
      if (!currentList || currentList.type !== 'ul') {
        flushList()
        currentList = { type: 'ul', items: [content] }
      } else {
        currentList.items.push(content)
      }
      return
    }

    const numberedMatch = trimmed.match(/^(\d+)\.\s+(.*)$/)
    if (numberedMatch) {
      const content = numberedMatch[2].trim()
      if (!currentList || currentList.type !== 'ol') {
        flushList()
        currentList = { type: 'ol', items: [content] }
      } else {
        currentList.items.push(content)
      }
      return
    }

    flushList()
    blocks.push(
      <p key={`p-${idx}`} className="leading-relaxed">
        {renderInline(line)}
      </p>
    )
  })

  flushList()

  return <div className="space-y-1.5">{blocks}</div>
}

/**
 * Khối Phản Hồi AI Tinh Gọn & Nhất Quán (Unified Single-Bubble AI Response)
 * - Gộp toàn bộ phản hồi văn bản và tiêu chí vào 1 khung duy nhất, loại bỏ thông tin gây nhiễu
 * - Danh sách Đề Xuất Phong Cách Netflix (Netflix-Style Recommendation Cards) hiển thị trực quan
 */
function AiAnswerBlock({
  response,
  userQuery,
  onAddToCart,
  addingBookId,
}: {
  response: AiAdvisorResponse
  userQuery: string
  onAddToCart: (book: BookListResponse, e: React.MouseEvent) => void
  addingBookId: string | null
}) {
  const [mobileView, setMobileView] = useState<'shelf' | 'compact'>('shelf')
  const { message, criteria, recommendations, usedFallback, fallbackReason } = response

  const getFallbackText = (reason: string | null) => {
    switch (reason) {
      case 'CRITERIA_EXTRACTION_FAILED':
        return 'Dịch vụ AI đang bận. Hệ thống tự động chuyển sang chế độ tìm kiếm trực tiếp trong kho sách.'
      case 'RANKING_FAILED':
        return 'Mô hình AI xếp hạng đang bận. Hệ thống hiển thị các cuốn sách từ kho dữ liệu thực tế.'
      case 'RETRIEVAL_FALLBACK':
        return 'Hệ thống kết hợp tìm kiếm ngữ nghĩa và tra cứu toàn văn trong kho sách để tìm ứng viên chính xác.'
      default:
        return 'Hệ thống chuyển sang chế độ đối sánh từ khoá trực tiếp.'
    }
  }

  // RETRIEVAL_FALLBACK chỉ là đổi nguồn tìm kiếm nội bộ (vector → full-text) — kết quả vẫn
  // đúng và câu trả lời vẫn đầy đủ → không hiện banner kẻo gây cảm giác "hỏng dù có kết quả".
  // Các lý do khác làm câu trả lời rơi về câu mẫu thì vẫn phải cảnh báo.
  const benignFallback = fallbackReason === 'RETRIEVAL_FALLBACK' && recommendations.length > 0
  const showFallbackBanner = usedFallback && !benignFallback

  return (
    <div className="space-y-3.5 max-w-4xl animate-in fade-in duration-300">
      {/* 1. KHỐI PHẢN HỒI VĂN BẢN DUY NHẤT (Single Unified AI Bubble) */}
      <div className="rounded-2xl rounded-tl-xs bg-card/90 dark:bg-slate-900/90 p-3.5 sm:p-5 text-xs sm:text-sm text-foreground leading-relaxed shadow-xs border border-border/80 space-y-2.5 sm:space-y-3">
        {showFallbackBanner && (
          <div className="rounded-xl bg-amber-500/10 border border-amber-500/20 px-3 py-2 text-xs text-amber-700 dark:text-amber-300 flex items-center gap-2">
            <span className="h-1.5 w-1.5 rounded-full bg-amber-500 shrink-0" />
            <span>{getFallbackText(fallbackReason)}</span>
          </div>
        )}

        {/* Lời giải thích và tư vấn đàm thoại tự nhiên với định dạng Markdown */}
        <FormattedChatMessage text={message} />

        {/* Tiêu chí nhận diện được gắn tinh gọn ở đáy khung câu trả lời */}
        {criteria && (criteria.topics?.length || criteria.level || criteria.maxPrice != null || criteria.minPrice != null || criteria.minRating != null) && (
          <div className="pt-2 border-t border-border/50 flex flex-wrap gap-1.5 items-center text-xs">
            <span className="font-bold text-muted-foreground mr-0.5 text-[10px] uppercase tracking-wider">
              Tiêu chí nhận diện:
            </span>
            {criteria.topics?.map((topic) => (
              <span
                key={topic}
                className="rounded-full bg-[#3155E8]/10 text-[#3155E8] px-2.5 py-0.5 font-bold text-[10px] sm:text-[11px]"
              >
                {topic}
              </span>
            ))}
            {criteria.level && (
              <span className="rounded-full bg-blue-100 dark:bg-blue-900/50 text-blue-700 dark:text-blue-300 px-2.5 py-0.5 font-bold text-[10px] sm:text-[11px]">
                {criteria.level === 'BEGINNER' ? 'Cơ bản' : criteria.level === 'INTERMEDIATE' ? 'Trung cấp' : 'Nâng cao'}
              </span>
            )}
            {criteria.minPrice != null && criteria.minPrice > 0 && (
              <span className="rounded-full bg-amber-100 dark:bg-amber-900/50 text-amber-700 dark:text-amber-300 px-2.5 py-0.5 font-bold text-[10px] sm:text-[11px]">
                &ge; {formatCurrency(criteria.minPrice)}
              </span>
            )}
            {criteria.maxPrice != null && criteria.maxPrice > 0 && (
              <span className="rounded-full bg-emerald-100 dark:bg-emerald-900/50 text-emerald-700 dark:text-emerald-300 px-2.5 py-0.5 font-bold text-[10px] sm:text-[11px]">
                &le; {formatCurrency(criteria.maxPrice)}
              </span>
            )}
            {criteria.minRating != null && criteria.minRating > 0 && (
              <span className="rounded-full bg-purple-100 dark:bg-purple-900/50 text-purple-700 dark:text-purple-300 px-2.5 py-0.5 font-bold text-[10px] sm:text-[11px]">
                &ge; {criteria.minRating}/5
              </span>
            )}
          </div>
        )}
      </div>

      {/* 2. KẾT QUẢ ĐỀ XUẤT SÁCH: Cung cấp chế độ Vuốt Ngang (Shelf) chống cuộn dài trên Mobile */}
      {recommendations && recommendations.length > 0 && (
        <div className="space-y-2 sm:space-y-3 pt-1">
          <div className="flex items-center justify-between gap-2 text-xs font-bold text-foreground">
            <span className="flex items-center gap-1.5 text-xs sm:text-sm font-extrabold">
              <Sparkles className="h-3.5 w-3.5 sm:h-4 sm:w-4 text-[#3155E8]" />
              Sách Đề Xuất Cho Bạn ({recommendations.length} cuốn)
            </span>

            {/* Chuyển chế độ xem trên Mobile: Vuốt ngang (Mặc định) vs Thu gọn */}
            <div className="flex items-center gap-1 bg-muted/60 p-0.5 rounded-lg border border-border/60 sm:hidden">
              <button
                type="button"
                onClick={() => setMobileView('shelf')}
                className={`px-2 py-0.5 text-[10px] font-bold rounded-md transition-all ${
                  mobileView === 'shelf'
                    ? 'bg-background text-[#3155E8] shadow-2xs'
                    : 'text-muted-foreground hover:text-foreground'
                }`}
                title="Xem dạng vuốt ngang không chiếm chiều cao"
              >
                Vuốt ngang
              </button>
              <button
                type="button"
                onClick={() => setMobileView('compact')}
                className={`px-2 py-0.5 text-[10px] font-bold rounded-md transition-all ${
                  mobileView === 'compact'
                    ? 'bg-background text-[#3155E8] shadow-2xs'
                    : 'text-muted-foreground hover:text-foreground'
                }`}
                title="Xem dạng danh sách siêu gọn"
              >
                Thu gọn
              </button>
            </div>

            <span className="text-[11px] text-muted-foreground font-medium hidden sm:inline">
              Tồn kho hiển thị theo dữ liệu thực tế
            </span>
          </div>

          {/* DẠNG 1: Vuốt ngang (Mặc định trên Mobile - Shelf Mode) & Grid trên Desktop */}
          {mobileView === 'shelf' ? (
            <div className="space-y-1.5">
              <div className="flex sm:grid sm:grid-cols-2 xl:grid-cols-3 gap-2.5 sm:gap-4 overflow-x-auto snap-x snap-mandatory no-scrollbar pb-2 pt-0.5 -mx-1 px-1 sm:mx-0 sm:px-0">
                {recommendations.map((rec, index) => (
                  <div key={rec.book.id} className="w-[195px] shrink-0 snap-start sm:w-auto flex flex-col">
                    <AiNetflixCard
                      book={rec.book}
                      score={rec.score}
                      reasons={rec.reasons}
                      index={index}
                      onAddToCart={onAddToCart}
                      isAddingCart={addingBookId === rec.book.id}
                    />
                  </div>
                ))}
              </div>

              {/* Chỉ dẫn vuốt ngang trên Mobile */}
              <div className="flex items-center justify-between text-[10px] text-muted-foreground sm:hidden px-1">
                <span>&larr; Vuốt ngang xem {recommendations.length} cuốn &rarr;</span>
                <span className="font-semibold text-emerald-600 dark:text-emerald-400">Tồn kho thực tế</span>
              </div>
            </div>
          ) : (
            /* DẠNG 2: Danh sách siêu gọn dạng hàng ngang (Compact List) trên Mobile */
            <div className="space-y-2 sm:hidden">
              {recommendations.map((rec, index) => (
                <AiNetflixCard
                  key={rec.book.id}
                  book={rec.book}
                  score={rec.score}
                  reasons={rec.reasons}
                  index={index}
                  onAddToCart={onAddToCart}
                  isAddingCart={addingBookId === rec.book.id}
                  compact={true}
                />
              ))}
            </div>
          )}
        </div>
      )}

      {/* Link tìm kiếm kho nếu 0 đề xuất (chỉ khi AI đã có tiêu chí — nếu đang hỏi thêm thông tin thì message đã đủ) */}
      {recommendations && recommendations.length === 0 && criteria && (
        <div className="rounded-2xl border border-dashed border-border/80 bg-muted/20 p-4 sm:p-5 text-center space-y-2">
          <p className="text-xs text-muted-foreground">
            Không tìm thấy cuốn sách nào khớp 100% với toàn bộ điều kiện lọc.
          </p>
          <Link
            to={`/books?q=${encodeURIComponent(userQuery)}`}
            className="inline-flex items-center gap-1.5 text-xs font-bold text-[#3155E8] hover:underline bg-[#3155E8]/10 px-4 py-2 rounded-full"
          >
            <Search className="h-3.5 w-3.5" /> Xem kết quả tìm kiếm mở rộng cho "{userQuery}" &rarr;
          </Link>
        </div>
      )}
    </div>
  )
}
