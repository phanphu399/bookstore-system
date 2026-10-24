/** DTO quản trị AI — khớp backend `/api/admin/ai` (AdminAiController). */

export interface RagMetricsSnapshot {
  ragQueries: number
  noContext: number
  refused: number
  fallback: number
  errors: number
  ingestSuccess: number
  ingestFailed: number
  ragMeanMs: number
  ragMaxMs: number
  ingestMeanMs: number
  ingestMaxMs: number
}

export interface AiConversationStats {
  total: number
  distinctUsers: number
  today: number
  likes: number
  dislikes: number
  messagesToday: number
}

export interface AiLlmInfo {
  provider: string
  model: string
  temperature: number
  maxTokens: number
  timeoutMs: number
}

export interface AiConfigSummary {
  advisorCandidateTopK: number
  advisorMaxRecommendations: number
  ragTopK: number
  ragScoreThreshold: number
  rateLimitEnabled: boolean
  rateLimitPerUser: number
  rateLimitAdmin: number
}

export interface AiDocumentStats {
  total: number
  completed: number
  processing: number
  pending: number
  failed: number
  chunks: number
}

export interface AiVectorStats {
  qdrantEnabled: boolean
  pending: number
  processing: number
  completed: number
  failed: number
}

export interface AiOverviewResponse {
  metrics: RagMetricsSnapshot
  conversations: AiConversationStats
  llm: AiLlmInfo
  config: AiConfigSummary
  documents: AiDocumentStats
  vector: AiVectorStats
}

/** Một khoá cấu hình runtime (nguồn ENV = mặc định, CUSTOM = admin đã ghi đè). */
export interface AiSettingItem {
  key: string
  label: string
  effectiveValue: string
  defaultValue: string
  source: string
  editable: boolean
  restartOnly: boolean
  overridden: boolean
}

export interface AiVectorStatsResponse {
  documents: AiDocumentStats
  vector: AiVectorStats
}

export interface AdminDocumentResponse {
  id: string
  /** null với tài liệu hệ thống/chính sách (không gắn sách). */
  bookId: string | null
  bookTitle: string | null
  fileName: string
  mimeType: string | null
  fileSizeBytes: number | null
  pageCount: number | null
  chunkCount: number
  status: string
  errorMessage: string | null
  embeddingVersion: number
  lastIndexedAt: string | null
  createdAt: string
  updatedAt: string
  /** Còn tệp gốc không — mất thì chỉ re-embed được từ chunk, không đổi được nội dung. */
  sourceAvailable: boolean
}

export interface AdminConversationQuery {
  page?: number
  size?: number
  kind?: string
  q?: string
}
