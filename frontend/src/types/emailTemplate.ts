/** Kiểu dữ liệu cho trang quản lý câu chữ email (docs/17 §4). */

export type EmailTemplateSource = 'DEFAULT' | 'OVERRIDE'

/** Một biến hợp lệ của template: chèn nhanh vào đoạn văn + giá trị dùng cho xem thử. */
export interface EmailTemplateVariable {
  name: string
  label: string
  example: string
  rawHtml: boolean
}

/** Một đoạn văn admin sửa được trong email. */
export interface EmailTemplateBlock {
  key: string
  label: string
  text: string
  defaultText: string
  required: boolean
  edited: boolean
}

export interface EmailTemplateResponse {
  key: string
  displayName: string
  description: string
  subject: string
  source: EmailTemplateSource
  blocks: EmailTemplateBlock[]
  variables: EmailTemplateVariable[]
  updatedAt?: string | null
}

export interface UpdateEmailTemplateRequest {
  subject: string
  blocks: Record<string, string>
}

export interface PreviewEmailTemplateRequest {
  subject?: string | null
  blocks?: Record<string, string>
  variables?: Record<string, string>
}

export interface EmailTemplatePreviewResponse {
  subject: string
  html: string
  text: string
}

export interface SendTestEmailTemplateRequest {
  subject?: string | null
  blocks?: Record<string, string>
  to?: string | null
  variables?: Record<string, string>
}
