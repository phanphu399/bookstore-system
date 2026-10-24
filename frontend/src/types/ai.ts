/** DTO AI Book Advisor — khớp backend (docs/07 §7, docs/08). */
import type { BookListResponse, BookLevel } from '@/types/catalog.ts'

export interface BookCriteria {
  topics: string[]
  level: BookLevel | null
  purposes: string[]
  targetReaders: string[]
  minPrice: number | null
  maxPrice: number | null
  minRating: number | null
}

export interface AiRecommendation {
  book: BookListResponse
  /** Điểm phù hợp do LLM đề xuất (đã clamp [0,1]); null khi fallback deterministic. */
  score: number | null
  reasons: string[]
}

export interface AiAdvisorMeta {
  provider: string
  model: string
  candidateCount: number
  latencyMs: number
  conversationId: string | null
}

export interface AiAdvisorResponse {
  intent: string
  criteria: BookCriteria | null
  recommendations: AiRecommendation[]
  message: string
  usedFallback: boolean
  fallbackReason: string | null
  meta: AiAdvisorMeta
}

export interface AiAdvisorRequest {
  query: string
  conversationId?: string | null
  /** Ảnh/file đã phân tích (nội dung dạng text) để AI xử lý đa phương thức. */
  attachments?: AiAttachmentPart[]
  /** Lượt chat gần nhất của phiên hiện tại — ngữ cảnh đa lượt cho khách vãng lai. */
  history?: AiChatTurnHistory[]
}

/** Một lượt chat trong lịch sử client gửi kèm (vai trò + nội dung). */
export interface AiChatTurnHistory {
  role: 'USER' | 'ASSISTANT'
  content: string
}

/** Một ảnh/file đính kèm đã được trích xuất thành text (đa phương thức). */
export interface AiAttachmentPart {
  name: string
  mimeType: string
  content: string
}

/** Kết quả phân tích ảnh/file từ endpoint /ai/attachments/analyze. */
export interface AttachmentAnalysisResponse {
  name: string
  mimeType: string
  kind: 'IMAGE' | 'PDF' | 'TEXT'
  content: string
  usedFallback: boolean
  provider: string | null
  model: string | null
  note: string | null
}

export type AiMessageRole = 'SYSTEM' | 'USER' | 'ASSISTANT' | 'TOOL'

export interface AiConversationView {
  id: string
  kind: string
  title: string
  createdAt: string
  updatedAt: string
}

export interface AiMessageView {
  id: string
  role: AiMessageRole
  content: string
  /** JSON chứa nguồn/fallback + snapshot đầy đủ phản hồi advisor (để tái dựng lịch sử). */
  meta?: string | null
  /** Thumbs up/down của người dùng: LIKE / DISLIKE (NULL = chưa đánh giá). */
  feedback?: string | null
  createdAt: string
}

export interface AiConversationDetail {
  conversation: AiConversationView
  messages: AiMessageView[]
}

/** Một lượt trong khung chat cục bộ (chỉ hiển thị, không thay thế lịch sử server). */
export interface ChatTurn {
  id: string
  query: string
  response: AiAdvisorResponse | null
  error: string | null
  /** Bước đang chạy khi phản hồi đang streaming (từ SSE). */
  streaming?: string | null
  /** Chữ đang hiện dần từ LLM (token) trước khi có phản hồi đầy đủ. */
  streamText?: string | null
  /** Ảnh/file đã phân tích kèm theo lượt này (chỉ hiển thị, không lưu server). */
  attachments?: AiAttachmentPart[]
  /** id message ASSISTANT trên server (có sau khi lượt được lưu). */
  messageId?: string | null
  /** Thumbs up/down của người dùng trên câu trả lời này. */
  feedback?: 'LIKE' | 'DISLIKE' | null
}
