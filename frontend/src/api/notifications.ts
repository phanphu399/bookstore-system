import { http } from '@/api/client.ts'
import type {
  UnreadCountResponse,
  UserNotificationListResponse,
} from '@/types/notifications.ts'

export const notificationsApi = {
  async list(): Promise<UserNotificationListResponse> {
    const { data } = await http.get<UserNotificationListResponse>('/me/notifications')
    return data
  },

  async unreadCount(): Promise<UnreadCountResponse> {
    const { data } = await http.get<UnreadCountResponse>('/me/notifications/unread-count')
    return data
  },

  async markRead(notificationId: string): Promise<void> {
    await http.post(`/me/notifications/${notificationId}/read`)
  },

  async markAllRead(): Promise<void> {
    await http.post('/me/notifications/read-all')
  },
}