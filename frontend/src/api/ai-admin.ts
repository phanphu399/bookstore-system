import { http } from '@/api/client.ts'
import { cleanParams } from '@/lib/params.ts'
import type { PageResponse } from '@/types/api.ts'
import type {
  AdminConversationQuery,
  AdminDocumentResponse,
  AiOverviewResponse,
  AiSettingItem,
  AiVectorStatsResponse,
} from '@/types/ai-admin.ts'
import type { AiConversationDetail, AiConversationView } from '@/types/ai.ts'

/**
 * API quản trị AI (`/api/admin/ai` → quyền `dashboard:view`). Ngoài ra dùng lại
 * `/api/ai/conversations` (ADMIN thấy tất cả + lọc) và `/api/documents` (quyền document:manage).
 */
export const aiAdminApi = {
  async overview(): Promise<AiOverviewResponse> {
    const { data } = await http.get<AiOverviewResponse>('/admin/ai/overview')
    return data
  },

  async settings(): Promise<AiSettingItem[]> {
    const { data } = await http.get<AiSettingItem[]>('/admin/ai/settings')
    return data
  },

  async updateSetting(key: string, value: string): Promise<AiSettingItem | null> {
    const { data } = await http.put<AiSettingItem | null>('/admin/ai/settings', { key, value })
    return data
  },

  async deleteSetting(key: string): Promise<void> {
    await http.delete(`/admin/ai/settings/${encodeURIComponent(key)}`)
  },

  async vectorStats(): Promise<AiVectorStatsResponse> {
    const { data } = await http.get<AiVectorStatsResponse>('/admin/ai/vector-stats')
    return data
  },

  async conversations(params: AdminConversationQuery = {}): Promise<PageResponse<AiConversationView>> {
    const { data } = await http.get<PageResponse<AiConversationView>>('/ai/conversations', {
      params: cleanParams(params),
    })
    return data
  },

  async conversation(id: string): Promise<AiConversationDetail> {
    const { data } = await http.get<AiConversationDetail>(`/ai/conversations/${encodeURIComponent(id)}`)
    return data
  },

  async deleteConversation(id: string): Promise<void> {
    await http.delete(`/ai/conversations/${encodeURIComponent(id)}`)
  },

  async documents(page = 1, size = 10): Promise<PageResponse<AdminDocumentResponse>> {
    const { data } = await http.get<PageResponse<AdminDocumentResponse>>('/documents', {
      params: cleanParams({ page, size }),
    })
    return data
  },

  async systemDocuments(page = 1, size = 10): Promise<PageResponse<AdminDocumentResponse>> {
    const { data } = await http.get<PageResponse<AdminDocumentResponse>>('/documents/system', {
      params: cleanParams({ page, size }),
    })
    return data
  },

  async uploadSystemDocument(file: File): Promise<AdminDocumentResponse> {
    const form = new FormData()
    form.append('file', file)
    const { data } = await http.post<AdminDocumentResponse>('/documents/system', form, {
      headers: { 'Content-Type': 'multipart/form-data' },
    })
    return data
  },

  async reindexDocument(id: string): Promise<AdminDocumentResponse> {
    const { data } = await http.post<AdminDocumentResponse>(`/documents/${encodeURIComponent(id)}/reindex`)
    return data
  },

  async retryDocument(id: string): Promise<AdminDocumentResponse> {
    const { data } = await http.post<AdminDocumentResponse>(`/documents/${encodeURIComponent(id)}/retry`)
    return data
  },

  async deleteDocument(id: string): Promise<void> {
    await http.delete(`/documents/${encodeURIComponent(id)}`)
  },
}
