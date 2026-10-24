/** Thông báo trong ứng dụng của người dùng (docs UC #14). */
export interface UserNotification {
  id: string
  type: string
  title: string
  body: string | null
  link: string | null
  readAt: string | null
  createdAt: string
}

export interface UserNotificationListResponse {
  items: UserNotification[]
  unreadCount: number
}

export interface UnreadCountResponse {
  unreadCount: number
}