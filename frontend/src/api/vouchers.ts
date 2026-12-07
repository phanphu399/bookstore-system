import { http } from '@/api/client.ts'
import { cleanParams } from '@/lib/params.ts'
import type { PageResponse } from '@/types/api.ts'
import type {
  BulkVoucherRequest,
  BulkVoucherResult,
  ClaimableVoucherResponse,
  CloneVoucherRequest,
  PublicVoucherResponse,
  SegmentRequest,
  SegmentSummary,
  SetFeaturedRequest,
  ShippingSettings,
  ShippingSettingsRequest,
  UserVoucherResponse,
  VoucherDetailResponse,
  VoucherListQuery,
  VoucherOverview,
  VoucherResponse,
  VoucherStats,
  VoucherUsagePoint,
  VoucherUsageResponse,
  VoucherUpsertRequest,
  VoucherValidationResponse,
  VoucherWalletCount,
} from '@/types/voucher.ts'

export interface VoucherPreviewItem {
  bookId: string
  quantity: number
}

function buildPreviewParams(
  base: Record<string, string | number | boolean | undefined>,
  items?: VoucherPreviewItem[],
): URLSearchParams {
  const params = new URLSearchParams()
  for (const [key, value] of Object.entries(base)) {
    if (value !== undefined && value !== '') {
      params.append(key, String(value))
    }
  }
  if (items && items.length > 0) {
    for (const item of items) {
      if (item.bookId && item.quantity > 0) {
        params.append('item', `${item.bookId}:${item.quantity}`)
      }
    }
  }
  return params
}

export const vouchersApi = {
  // ---------------------------------------------------- Khách hàng

  /** Kiểm tra mã trước khi thanh toán (xem trước số tiền giảm, không tiêu thụ). */
  /** `phone` chỉ cần cho khách vãng lai — đếm lượt dùng theo SĐT (V60). */
  async validate(
    code: string,
    orderAmount: number,
    shippingFee: number,
    phone?: string,
    items?: VoucherPreviewItem[],
  ): Promise<VoucherValidationResponse> {
    const { data } = await http.post<VoucherValidationResponse>('/vouchers/validate', {
      code,
      orderAmount,
      shippingFee,
      phone: phone || undefined,
      items: items && items.length > 0 ? items : undefined,
    })
    return data
  },

  /**
   * Mã khách đang có và dùng được với đơn hiện tại, tốt nhất trở lên.
   * Đây là endpoint chính của màn checkout — thay vì bắt khách nhớ mã rồi nhập thử.
   */
  async mine(
    orderAmount: number,
    shippingFee = 0,
    items?: VoucherPreviewItem[],
  ): Promise<VoucherValidationResponse[]> {
    const { data } = await http.get<VoucherValidationResponse[]>('/vouchers/mine', {
      params: buildPreviewParams({ orderAmount, shippingFee }, items),
    })
    return data
  },

  /** Mã tốt nhất cho đơn hiện tại — dùng cho nút "Áp mã tốt nhất". */
  async best(
    orderAmount: number,
    shippingFee = 0,
    includeWallet = false,
    items?: VoucherPreviewItem[],
  ): Promise<VoucherValidationResponse> {
    const { data } = await http.get<VoucherValidationResponse>('/vouchers/best', {
      params: buildPreviewParams(
        { orderAmount, shippingFee, includeWallet: includeWallet || undefined },
        items,
      ),
    })
    return data
  },

  /** Ví mã của khách. */
  async wallet(): Promise<UserVoucherResponse[]> {
    const { data } = await http.get<UserVoucherResponse[]>('/vouchers/wallet')
    return data
  },

  /** Số mã theo nhóm — badge/tab trên trang ví. */
  async walletCount(): Promise<VoucherWalletCount> {
    const { data } = await http.get<VoucherWalletCount>('/vouchers/wallet/count')
    return data
  },

  async claim(voucherId: string): Promise<UserVoucherResponse> {
    const { data } = await http.post<UserVoucherResponse>(`/vouchers/${voucherId}/claim`)
    return data
  },

  /** Public — không cần auth, dùng cho FlashSaleSection trang chủ. */
  async getFeatured(): Promise<PublicVoucherResponse[]> {
    const { data } = await http.get<PublicVoucherResponse[]>('/vouchers/featured')
    return data
  },

  /** Danh sách mã cho phép tự nhận vào ví. */
  async claimable(): Promise<ClaimableVoucherResponse[]> {
    const { data } = await http.get<ClaimableVoucherResponse[]>('/vouchers/claimable')
    return data
  },

  // ---------------------------------------------------- Quản trị

  async search(query: VoucherListQuery): Promise<PageResponse<VoucherResponse>> {
    const { data } = await http.get<PageResponse<VoucherResponse>>('/admin/vouchers', {
      params: cleanParams(query),
    })
    return data
  },

  async overview(): Promise<VoucherOverview> {
    const { data } = await http.get<VoucherOverview>('/admin/vouchers/overview')
    return data
  },

  async get(id: string): Promise<VoucherDetailResponse> {
    const { data } = await http.get<VoucherDetailResponse>(`/admin/vouchers/${id}`)
    return data
  },

  async create(payload: VoucherUpsertRequest): Promise<VoucherDetailResponse> {
    const { data } = await http.post<VoucherDetailResponse>('/admin/vouchers', payload)
    return data
  },

  async update(id: string, payload: VoucherUpsertRequest): Promise<VoucherDetailResponse> {
    const { data } = await http.put<VoucherDetailResponse>(`/admin/vouchers/${id}`, payload)
    return data
  },

  async clone(id: string, code?: string): Promise<VoucherDetailResponse> {
    const payload: CloneVoucherRequest = code ? { code } : {}
    const { data } = await http.post<VoucherDetailResponse>(`/admin/vouchers/${id}/clone`, payload)
    return data
  },

  async activate(id: string): Promise<VoucherDetailResponse> {
    const { data } = await http.post<VoucherDetailResponse>(`/admin/vouchers/${id}/activate`)
    return data
  },

  async deactivate(id: string): Promise<VoucherDetailResponse> {
    const { data } = await http.post<VoucherDetailResponse>(`/admin/vouchers/${id}/deactivate`)
    return data
  },

  async remove(id: string): Promise<void> {
    await http.delete(`/admin/vouchers/${id}`)
  },

  async bulk(payload: BulkVoucherRequest): Promise<BulkVoucherResult> {
    const { data } = await http.post<BulkVoucherResult>('/admin/vouchers/bulk', payload)
    return data
  },

  async stats(id: string): Promise<VoucherStats> {
    const { data } = await http.get<VoucherStats>(`/admin/vouchers/${id}/stats`)
    return data
  },

  async series(id: string, days = 30): Promise<VoucherUsagePoint[]> {
    const { data } = await http.get<VoucherUsagePoint[]>(`/admin/vouchers/${id}/series`, {
      params: cleanParams({ days }),
    })
    return data
  },

  async usages(id: string, page = 1, size = 10): Promise<PageResponse<VoucherUsageResponse>> {
    const { data } = await http.get<PageResponse<VoucherUsageResponse>>(
      `/admin/vouchers/${id}/usages`,
      { params: cleanParams({ page, size }) },
    )
    return data
  },

  /** Ghim/bỏ ghim lên Flash Sale trang chủ. */
  async setFeatured(id: string, payload: SetFeaturedRequest): Promise<VoucherDetailResponse> {
    const { data } = await http.patch<VoucherDetailResponse>(
      `/admin/vouchers/${id}/featured`,
      payload,
    )
    return data
  },

  // ---------------------------------------------------- Phân khúc khách hàng

  async listSegments(): Promise<SegmentSummary[]> {
    const { data } = await http.get<SegmentSummary[]>('/admin/vouchers/segments')
    return data
  },

  async createSegment(payload: SegmentRequest): Promise<SegmentSummary> {
    const { data } = await http.post<SegmentSummary>('/admin/vouchers/segments', payload)
    return data
  },

  async updateSegment(id: string, payload: SegmentRequest): Promise<SegmentSummary> {
    const { data } = await http.put<SegmentSummary>(`/admin/vouchers/segments/${id}`, payload)
    return data
  },

  async deleteSegment(id: string): Promise<void> {
    await http.delete(`/admin/vouchers/segments/${id}`)
  },

  async addSegmentMembers(id: string, userIds: string[]): Promise<SegmentSummary> {
    const { data } = await http.post<SegmentSummary>(
      `/admin/vouchers/segments/${id}/members`,
      userIds,
    )
    return data
  },

  async removeSegmentMembers(id: string, userIds: string[]): Promise<SegmentSummary> {
    const { data } = await http.delete<SegmentSummary>(
      `/admin/vouchers/segments/${id}/members`,
      { data: userIds },
    )
    return data
  },

  // ---------------------------------------------------- Vận chuyển

  async getShipping(): Promise<ShippingSettings> {
    const { data } = await http.get<ShippingSettings>('/admin/vouchers/shipping')
    return data
  },

  async updateShipping(payload: ShippingSettingsRequest): Promise<ShippingSettings> {
    const { data } = await http.put<ShippingSettings>('/admin/vouchers/shipping', payload)
    return data
  },
}