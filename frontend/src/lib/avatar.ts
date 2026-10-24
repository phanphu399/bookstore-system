/**
 * Utility tạo avatar tự động bằng DiceBear 9.x bộ sưu tập "personas"
 * Phân tách nhân vật người chuẩn xác theo giới tính (Nam / Nữ / Khác).
 */

export type NormalizedGender = 'male' | 'female' | null

/**
 * Chuẩn hóa đầu vào giới tính:
 * - Ánh xạ MALE / NAM / trai / boy / m... thành 'male'
 * - Ánh xạ FEMALE / NU / nữ / gai / gái / girl / f... thành 'female'
 * - Các giá trị khác hoặc rỗng trả về null
 */
export function normalizeGender(gender?: string | null): NormalizedGender {
  if (!gender) return null
  const clean = gender.trim().toLowerCase()
  if (['male', 'nam', 'trai', 'boy', 'm', 'đàn ông', 'dan ong'].includes(clean)) {
    return 'male'
  }
  if (['female', 'nu', 'nữ', 'gai', 'gái', 'girl', 'f', 'phụ nữ', 'phu nu'].includes(clean)) {
    return 'female'
  }
  return null
}

/**
 * Cấu trúc URL endpoint DiceBear 9.x personas:
 * - Base URL: https://api.dicebear.com/9.x/personas/svg
 * - Cơ chế Seed theo giới tính: ghép tiền tố giới tính vào seed (ví dụ: male-John, female-Mary)
 * - Bảng màu nền thanh lịch: backgroundColor=b6e3f4,c0aede,d1d4f9,ffd5dc,ffdfbf
 */
export function getGeneratedAvatarUrl(seed: string, gender?: string | null): string {
  const safeSeed = (seed || 'user').trim()
  const genderKey = normalizeGender(gender)
  const effectiveSeed = genderKey ? `${genderKey}-${safeSeed}` : safeSeed

  const baseUrl = 'https://api.dicebear.com/9.x/personas/svg'
  const bgPalette = 'b6e3f4,c0aede,d1d4f9,ffd5dc,ffdfbf'

  return `${baseUrl}?seed=${encodeURIComponent(effectiveSeed)}&backgroundColor=${bgPalette}`
}
