/** Tiện ích đánh giá độ mạnh mật khẩu và mức khớp khi xác nhận (docs/06 §3.1, §3.2). */

export interface PasswordStrength {
  /** 0..5 theo số tiêu chí đạt (độ dài ≥8, chữ thường, chữ hoa, chữ số, ký tự đặc biệt). */
  score: number
  label: string
  /** Class màu thanh/label (tailwind). */
  color: string
  textColor: string
  suggestions: string[]
  /** Đạt chính sách backend: ≥8 ký tự, có chữ hoa + chữ thường + chữ số. */
  passed: boolean
}

export function passwordStrength(password: string): PasswordStrength {
  const length = password.length
  const hasLower = /[a-z]/.test(password)
  const hasUpper = /[A-Z]/.test(password)
  const hasDigit = /\d/.test(password)
  const hasSymbol = /[^A-Za-z0-9]/.test(password)

  const score = [length >= 8, hasLower, hasUpper, hasDigit, hasSymbol].filter(Boolean).length

  const suggestions: string[] = []
  if (length < 8) suggestions.push('Tối thiểu 8 ký tự')
  if (!hasLower) suggestions.push('Thêm chữ thường (a-z)')
  if (!hasUpper) suggestions.push('Thêm chữ hoa (A-Z)')
  if (!hasDigit) suggestions.push('Thêm chữ số (0-9)')
  if (!hasSymbol) suggestions.push('Thêm ký tự đặc biệt như !@#')

  let label = 'Rất yếu'
  let color = 'bg-red-500'
  if (score === 2) {
    label = 'Yếu'
    color = 'bg-orange-500'
  } else if (score === 3) {
    label = 'Khá'
    color = 'bg-yellow-500'
  } else if (score === 4) {
    label = 'Tốt'
    color = 'bg-lime-500'
  } else if (score === 5) {
    label = 'Mạnh'
    color = 'bg-green-500'
  }

  return {
    score,
    label,
    color,
    textColor: color.replace('bg-', 'text-'),
    suggestions,
    passed: length >= 8 && hasLower && hasUpper && hasDigit,
  }
}

/** Tỷ lệ khớp 0..1 để dựng thanh tiến độ bên ô "Xác nhận mật khẩu". */
export function confirmMatchRatio(password: string, confirm: string): number {
  if (!password) return 0
  let i = 0
  while (i < password.length && i < confirm.length && password[i] === confirm[i]) i++
  const max = Math.max(password.length, confirm.length) || 1
  return i / max
}