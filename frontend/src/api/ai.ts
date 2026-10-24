import { http, refreshAccessToken } from '@/api/client.ts'
import { env } from '@/lib/env.ts'
import { tokenStorage } from '@/lib/auth-storage.ts'
import { cleanParams } from '@/lib/params.ts'
import type { PageResponse, PageParams } from '@/types/api.ts'
import type {
  AiAdvisorRequest,
  AiAdvisorResponse,
  AiConversationDetail,
  AiConversationView,
  AttachmentAnalysisResponse,
} from '@/types/ai.ts'

/**
 * AI Book Advisor (docs/07 A7). Advisor (search/stream/advisor) không bắt buộc
 * phiên — khách vãng lai dùng được qua bong bóng chat (backend rate-limit riêng);
 * các endpoint hội thoại/feedback/đính kèm vẫn cần auth + `ai:use`. Ket qua duoc
 * backend kiem chung va hydrate tu PostgreSQL nen an toan khi hien thi truc tiep.
 */
export const aiApi = {
  async advise(payload: AiAdvisorRequest): Promise<AiAdvisorResponse> {
    const { data } = await http.post<AiAdvisorResponse>('/ai/search', payload)
    return data
  },

  /** Phân tích ảnh/file đính kèm: vision OCR/model đọc ảnh hoặc trích text PDF/TXT. */
  async analyzeAttachment(file: File): Promise<AttachmentAnalysisResponse> {
    const form = new FormData()
    form.append('file', file)
    // Phải ghi đè Content-Type thành multipart/form-data: instance http đặt mặc định
    // application/json khiến FormData gửi sai kiểu → Spring trả 415.
    const { data } = await http.post<AttachmentAnalysisResponse>('/ai/attachments/analyze', form, {
      headers: { 'Content-Type': 'multipart/form-data' },
      timeout: 60000,
    })
    return data
  },

  async conversations(params: PageParams = {}): Promise<PageResponse<AiConversationView>> {
    const { data } = await http.get<PageResponse<AiConversationView>>('/ai/conversations', {
      params: cleanParams(params),
    })
    return data
  },

  async conversation(id: string): Promise<AiConversationDetail> {
    const { data } = await http.get<AiConversationDetail>(
      `/ai/conversations/${encodeURIComponent(id)}`,
    )
    return data
  },

  async deleteConversation(id: string): Promise<void> {
    await http.delete(`/ai/conversations/${encodeURIComponent(id)}`)
  },

  async clearConversations(): Promise<void> {
    await http.delete('/ai/conversations')
  },

  /** Ghi nhận thumbs up/down (LIKE/DISLIKE hoặc null để xoá) cho câu trả lời AI. */
  async setFeedback(messageId: string, feedback: 'LIKE' | 'DISLIKE' | null): Promise<void> {
    await http.post(`/ai/messages/${encodeURIComponent(messageId)}/feedback`, {
      feedback: feedback ?? '',
    })
  },
}

export type AdvisorStreamEvent =
  | { type: 'conn' }
  | { type: 'stage'; stage: string }
  | { type: 'token'; text: string }
  | { type: 'done'; result: AiAdvisorResponse }
  | { type: 'error'; message: string }

/**
 * AI advisor streaming qua SSE (`/ai/search/stream`). Giữ toàn bộ đảm bảo của bản
 * đồng bộ; client nhận các sự kiện tiến độ, các mảnh chữ `token` (hiện dần) rồi kết
 * quả cuối ở event `done` (chữ stream chỉ là bản xem trước, luôn được thay bằng `done`).
 * Dùng fetch thay axios vì cần đọc dòng `text/event-stream` theo từng chunk.
 */
export async function streamAdvise(
  payload: AiAdvisorRequest,
  onEvent: (event: AdvisorStreamEvent) => void,
  signal?: AbortSignal,
): Promise<AiAdvisorResponse> {
  const streamUrl = `${env.apiBaseUrl}/ai/search/stream`
  const doFetch = (token: string | null): Promise<Response> =>
    fetch(streamUrl, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
      },
      body: JSON.stringify(payload),
      signal,
    })

  let token = tokenStorage.getAccessToken()
  let response = await doFetch(token)

  // Token hết hạn giữa phiên: refresh 1 lần rồi retry (giống interceptor axios).
  if (response.status === 401) {
    try {
      token = await refreshAccessToken()
      response = await doFetch(token)
    } catch {
      // Refresh thất bại → giữ response 401 gốc để hiển thị lỗi đăng nhập.
    }
  }

  if (!response.ok) {
    const body = (await response.json().catch(() => null)) as { message?: string } | null
    throw new Error(body?.message || `Lỗi máy chủ (${response.status})`)
  }

  const contentType = response.headers.get('content-type') ?? ''
  if (!contentType.includes('text/event-stream')) {
    const data = (await response.json().catch(() => null)) as AiAdvisorResponse | null
    if (!data) throw new Error('Phản hồi máy chủ không hợp lệ.')
    onEvent({ type: 'done', result: data })
    return data
  }

  const reader = response.body?.getReader()
  if (!reader) throw new Error('Trình duyệt không hỗ trợ streaming.')

  const decoder = new TextDecoder()
  let buffer = ''
  let result: AiAdvisorResponse | null = null
  let streamError: string | null = null

  for (;;) {
    const chunk = await reader.read()
    buffer += decoder.decode(chunk.value ?? new Uint8Array(), { stream: !chunk.done })
    const blocks = buffer.split('\n\n')
    buffer = blocks.pop() ?? ''
    for (const block of blocks) {
      const parsed = parseSseBlock(block)
      if (!parsed) continue
      if (parsed.name === 'done') {
        try {
          result = JSON.parse(parsed.data) as AiAdvisorResponse
          onEvent({ type: 'done', result })
        } catch {
          streamError = 'Phản hồi streaming từ máy chủ không hợp lệ.'
        }
      } else if (parsed.name === 'stage') {
        const data = JSON.parse(parsed.data) as { stage?: string }
        onEvent({ type: 'stage', stage: data?.stage ?? 'processing' })
      } else if (parsed.name === 'token') {
        const data = JSON.parse(parsed.data) as { text?: string }
        if (data?.text) onEvent({ type: 'token', text: data.text })
      } else if (parsed.name === 'conn') {
        onEvent({ type: 'conn' })
      } else if (parsed.name === 'error') {
        const data = JSON.parse(parsed.data) as { message?: string }
        streamError = data?.message ?? 'Lỗi streaming từ máy chủ.'
        onEvent({ type: 'error', message: streamError })
      }
    }
    if (chunk.done) break
  }

  if (streamError) throw new Error(streamError)
  if (!result) throw new Error('Kết nối streaming bị đóng trước khi nhận được kết quả.')
  return result
}

function parseSseBlock(block: string): { name: string; data: string } | null {
  const lines = block.split('\n')
  let name = 'message'
  const dataLines: string[] = []
  for (const line of lines) {
    if (line.startsWith('event:')) name = line.slice(6).trim()
    else if (line.startsWith('data:')) dataLines.push(line.slice(5).trimStart())
    else if (line.startsWith(':')) continue
  }
  if (dataLines.length === 0) return null
  return { name, data: dataLines.join('\n') }
}
