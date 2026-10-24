export interface UserAddress {
  id: string
  recipientName: string
  phone: string
  province?: string | null
  district?: string | null
  ward?: string | null
  detailAddress: string
  fullAddress: string
  latitude?: number | null
  longitude?: number | null
  isDefault: boolean
  createdAt: string
  updatedAt: string
}

export interface CreateAddressDto {
  recipientName: string
  phone: string
  province?: string | null
  district?: string | null
  ward?: string | null
  detailAddress: string
  fullAddress?: string
  latitude?: number | null
  longitude?: number | null
  isDefault?: boolean
}

export type UpdateAddressDto = CreateAddressDto
