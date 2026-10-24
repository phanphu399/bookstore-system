import { http } from '@/api/client.ts'
import type { CreateAddressDto, UpdateAddressDto, UserAddress } from '@/types/address.ts'

export const addressesApi = {
  async list(): Promise<UserAddress[]> {
    const { data } = await http.get<UserAddress[]>('/me/addresses')
    return data
  },

  async get(id: string): Promise<UserAddress> {
    const { data } = await http.get<UserAddress>(`/me/addresses/${id}`)
    return data
  },

  async create(dto: CreateAddressDto): Promise<UserAddress> {
    const { data } = await http.post<UserAddress>('/me/addresses', dto)
    return data
  },

  async update(id: string, dto: UpdateAddressDto): Promise<UserAddress> {
    const { data } = await http.put<UserAddress>(`/me/addresses/${id}`, dto)
    return data
  },

  async delete(id: string): Promise<void> {
    await http.delete(`/me/addresses/${id}`)
  },

  async setDefault(id: string): Promise<UserAddress> {
    const { data } = await http.patch<UserAddress>(`/me/addresses/${id}/default`)
    return data
  },
}
