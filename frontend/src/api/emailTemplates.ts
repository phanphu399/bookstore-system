import { http } from '@/api/client.ts'
import type {
  EmailTemplatePreviewResponse,
  EmailTemplateResponse,
  PreviewEmailTemplateRequest,
  SendTestEmailTemplateRequest,
  UpdateEmailTemplateRequest,
} from '@/types/emailTemplate.ts'

/** Quản lý câu chữ các đoạn văn trong email cho admin (docs/17). Yêu cầu quyền notification:manage. */
export const emailTemplatesApi = {
  async list(): Promise<EmailTemplateResponse[]> {
    const { data } = await http.get<EmailTemplateResponse[]>('/admin/email-templates')
    return data
  },

  async get(key: string): Promise<EmailTemplateResponse> {
    const { data } = await http.get<EmailTemplateResponse>(`/admin/email-templates/${key}`)
    return data
  },

  async update(
    key: string,
    payload: UpdateEmailTemplateRequest,
  ): Promise<EmailTemplateResponse> {
    const { data } = await http.put<EmailTemplateResponse>(`/admin/email-templates/${key}`, payload)
    return data
  },

  /** Xoá bản ghi đè → câu chữ quay về bản mặc định trong code. */
  async reset(key: string): Promise<void> {
    await http.delete(`/admin/email-templates/${key}`)
  },

  /** Xem thử bản đang soạn (chưa lưu cũng được), chỉ render, không gửi mail. */
  async preview(
    key: string,
    payload: PreviewEmailTemplateRequest = {},
  ): Promise<EmailTemplatePreviewResponse> {
    const { data } = await http.post<EmailTemplatePreviewResponse>(
      `/admin/email-templates/${key}/preview`,
      payload,
    )
    return data
  },

  /** Gửi thử tới email của chính quản trị viên đang đăng nhập. */
  async sendTest(key: string, payload: SendTestEmailTemplateRequest): Promise<void> {
    await http.post(`/admin/email-templates/${key}/send-test`, payload)
  },
}
