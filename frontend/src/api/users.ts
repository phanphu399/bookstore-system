import { http } from '@/api/client.ts'
import { cleanParams } from '@/lib/params.ts'
import type { PageResponse } from '@/types/api.ts'
import type {
  AdminCreateUserRequest,
  AdminLockUserRequest,
  AdminUpdateUserRequest,
  ChangePasswordRequest,
  UpdateProfileRequest,
  UserListQuery,
  UserResponse,
} from '@/types/auth.ts'

/** Hồ sơ cá nhân (/api/me). */
export const meApi = {
  async get(): Promise<UserResponse> {
    const { data } = await http.get<UserResponse>('/me')
    return data
  },
  async update(payload: UpdateProfileRequest): Promise<UserResponse> {
    const { data } = await http.put<UserResponse>('/me', payload)
    return data
  },
  async changePassword(payload: ChangePasswordRequest): Promise<void> {
    await http.put('/me/password', payload)
  },
  /** Heartbeat presence (throttled backend): giữ trạng thái online khi tab mở. */
  async heartbeat(): Promise<void> {
    await http.post('/me/heartbeat')
  },
}

/** Quản trị người dùng (/api/users) — admin. */
export const usersApi = {
  async search(query: UserListQuery = {}): Promise<PageResponse<UserResponse>> {
    const { data } = await http.get<PageResponse<UserResponse>>('/users', {
      params: cleanParams(query),
    })
    return data
  },
  /**
   * Dan sách theo bộ lọc để xuất CSV — tách khỏi `search` vì endpoint đó luôn phân trang
   * (trước đây nút "Xuất CSV" chỉ tải đúng 10 dòng của trang đang xem).
   */
  async exportList(query: UserListQuery = {}): Promise<UserResponse[]> {
    const { data } = await http.get<UserResponse[]>('/users/export', {
      params: cleanParams(query),
    })
    return data
  },
  async get(id: string): Promise<UserResponse> {
    const { data } = await http.get<UserResponse>(`/users/${id}`)
    return data
  },
  async create(payload: AdminCreateUserRequest): Promise<UserResponse> {
    const { data } = await http.post<UserResponse>('/users', payload)
    return data
  },
  async update(id: string, payload: AdminUpdateUserRequest): Promise<UserResponse> {
    const { data } = await http.put<UserResponse>(`/users/${id}`, payload)
    return data
  },
  async lock(id: string, payload?: AdminLockUserRequest): Promise<void> {
    await http.patch(`/users/${id}/lock`, payload)
  },
  async unlock(id: string): Promise<void> {
    await http.patch(`/users/${id}/unlock`)
  },
  async remove(id: string): Promise<void> {
    await http.delete(`/users/${id}`)
  },
}
