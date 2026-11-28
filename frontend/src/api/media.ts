import { http } from '@/api/client.ts'

export type MediaTarget = 'books' | 'banners'

export interface MediaUploadResponse {
  url: string
  publicId: string
  width: number | null
  height: number | null
  format: string | null
  bytes: number | null
}

/** Upload ảnh quản trị qua Spring Boot lên Cloudinary. */
export const mediaApi = {
  async upload(file: File, target: MediaTarget = 'books'): Promise<MediaUploadResponse> {
    const form = new FormData()
    form.append('file', file)
    const { data } = await http.post<MediaUploadResponse>('/admin/media/upload', form, {
      params: { target },
      headers: { 'Content-Type': 'multipart/form-data' },
      timeout: 60000,
    })
    return data
  },
}
