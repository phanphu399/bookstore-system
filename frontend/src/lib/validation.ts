import { z } from 'zod'

/** Schema + helper validate form (docs 05 §5: dùng zod). */

const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
const passwordRegex = /^(?=.*[a-z])(?=.*[A-Z])(?=.*\d).+$/
const passwordMessage = 'Mật khẩu phải có chữ hoa, chữ thường và chữ số'
const phoneRegex = /^(0|\+84)(3|5|7|8|9)[0-9]{8}$/
const phoneMessage = 'Số điện thoại di động Việt Nam không hợp lệ'
const optionalPhone = z
  .string()
  .trim()
  .regex(phoneRegex, phoneMessage)
  .optional()
  .or(z.literal(''))
const otpCodeRegex = /^\d{6}$/
const otpCodeMessage = 'Mã xác thực gồm 6 chữ số'

export const loginSchema = z.object({
  // Cho phép nhập email hoặc tài khoản (tài khoản quản trị "admin" không phải email).
  email: z.string().min(1, 'Vui lòng nhập email hoặc tài khoản'),
  password: z.string().min(1, 'Vui lòng nhập mật khẩu'),
})

export const registerSchema = z
  .object({
    fullName: z.string().trim().min(1, 'Vui lòng nhập họ tên').max(120, 'Tối đa 120 ký tự'),
    email: z.string().min(1, 'Vui lòng nhập email').regex(emailRegex, 'Email không hợp lệ'),
    phone: optionalPhone,
    password: z
      .string()
      .min(8, 'Mật khẩu tối thiểu 8 ký tự')
      .max(72, 'Tối đa 72 ký tự')
      .regex(passwordRegex, passwordMessage),
    confirmPassword: z.string().min(1, 'Vui lòng xác nhận mật khẩu'),
    otpCode: z.string().trim().regex(otpCodeRegex, otpCodeMessage),
  })
  .refine((data) => data.password === data.confirmPassword, {
    path: ['confirmPassword'],
    message: 'Mật khẩu xác nhận không khớp',
  })

export const forgotPasswordSchema = z.object({
  email: z.string().min(1, 'Vui lòng nhập email').regex(emailRegex, 'Email không hợp lệ'),
})

export const resetPasswordSchema = z
  .object({
    password: z
      .string()
      .min(8, 'Mật khẩu tối thiểu 8 ký tự')
      .max(72, 'Tối đa 72 ký tự')
      .regex(passwordRegex, passwordMessage),
    confirmPassword: z.string().min(1, 'Vui lòng xác nhận mật khẩu'),
  })
  .refine((data) => data.password === data.confirmPassword, {
    path: ['confirmPassword'],
    message: 'Mật khẩu xác nhận không khớp',
  })

export const profileSchema = z.object({
  fullName: z.string().trim().min(1, 'Vui lòng nhập họ tên').max(120, 'Tối đa 120 ký tự'),
  phone: optionalPhone,
  avatarUrl: z
    .string()
    .trim()
    .url('URL không hợp lệ')
    .optional()
    .or(z.literal('')),
  preferredCategories: z.array(z.string()).optional(),
  interestedSkills: z.array(z.string()).optional(),
  readingLevel: z.string().optional().nullable(),
  bio: z.string().max(500, 'Tối đa 500 ký tự').optional().nullable(),
})

export const changePasswordSchema = z
  .object({
    currentPassword: z.string().min(1, 'Vui lòng nhập mật khẩu hiện tại'),
    newPassword: z
      .string()
      .min(8, 'Mật khẩu tối thiểu 8 ký tự')
      .max(72, 'Tối đa 72 ký tự')
      .regex(passwordRegex, passwordMessage),
    confirmPassword: z.string().min(1, 'Vui lòng xác nhận mật khẩu'),
  })
  .refine((data) => data.newPassword === data.confirmPassword, {
    path: ['confirmPassword'],
    message: 'Mật khẩu xác nhận không khớp',
  })

export const checkoutSchema = z.object({
  shippingName: z.string().trim().min(1, 'Vui lòng nhập tên người nhận').max(120),
  shippingPhone: z
    .string()
    .trim()
    .regex(phoneRegex, phoneMessage),
  shippingAddress: z.string().trim().min(1, 'Vui lòng nhập địa chỉ').max(255),
  // Chỉ khách vãng lai điền (tuỳ chọn) để nhận thư xác nhận đơn.
  email: z
    .string()
    .trim()
    .max(255, 'Tối đa 255 ký tự')
    .refine((value) => value === '' || emailRegex.test(value), { message: 'Email không hợp lệ' })
    .optional()
    .or(z.literal('')),
  note: z.string().trim().max(500, 'Tối đa 500 ký tự').optional().or(z.literal('')),
})

export const reviewSchema = z.object({
  rating: z.number().int().min(1, 'Chọn số sao').max(5, 'Tối đa 5 sao'),
  title: z.string().trim().max(160, 'Tối đa 160 ký tự').optional().or(z.literal('')),
  content: z.string().trim().max(2000, 'Tối đa 2000 ký tự').optional().or(z.literal('')),
})

export const categorySchema = z.object({
  name: z.string().trim().min(1, 'Vui lòng nhập tên').max(120),
  description: z.string().trim().max(500, 'Tối đa 500 ký tự').optional().or(z.literal('')),
})

const yearField = (label: string) =>
  z
    .union([z.string().trim(), z.number(), z.null(), z.undefined()])
    .transform((value) => (value === '' || value == null ? null : Number(value)))
    .refine((value) => value == null || (Number.isInteger(value) && value >= 1000 && value <= 2100), {
      message: `${label} phải là năm từ 1000 đến 2100`,
    })

const urlField = (label: string) =>
  z
    .string()
    .trim()
    .max(500, 'Tối đa 500 ký tự')
    .refine((value) => value === '' || /^(https?:\/\/|\/)/i.test(value) || /^[a-z0-9-]+(\.[a-z0-9-]+)+/i.test(value), {
      message: `${label} phải là http://, https:// hoặc tên miền`,
    })

export const authorSchema = z.object({
  name: z.string().trim().min(1, 'Vui lòng nhập tên').max(160),
  bio: z.string().trim().max(2000, 'Tối đa 2000 ký tự').optional().or(z.literal('')),
  country: z.string().trim().max(80, 'Tối đa 80 ký tự').optional().or(z.literal('')),
  birthYear: yearField('Năm sinh'),
  deathYear: yearField('Năm mất'),
  photoUrl: urlField('Ảnh tác giả'),
  website: urlField('Website'),
})

export const publisherSchema = z.object({
  name: z.string().trim().min(1, 'Vui lòng nhập tên').max(160),
  address: z.string().trim().max(255, 'Tối đa 255 ký tự').optional().or(z.literal('')),
  website: urlField('Website'),
  phone: z.string().trim().max(50, 'Tối đa 50 ký tự').optional().or(z.literal('')),
  email: z
    .string()
    .trim()
    .max(255, 'Tối đa 255 ký tự')
    .refine((value) => value === '' || /^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(value), {
      message: 'Email không hợp lệ',
    }),
  description: z.string().trim().max(2000, 'Tối đa 2000 ký tự').optional().or(z.literal('')),
  country: z.string().trim().max(80, 'Tối đa 80 ký tự').optional().or(z.literal('')),
  logoUrl: urlField('Logo'),
  foundedYear: yearField('Năm thành lập'),
})

export const bookSchema = z.object({
  title: z.string().trim().min(1, 'Vui lòng nhập tiêu đề').max(255),
  price: z.number({ message: 'Giá không hợp lệ' }).min(0, 'Giá không được âm'),
  quantity: z.number({ message: 'Số lượng không hợp lệ' }).int('Phải là số nguyên').min(0, 'Không được âm'),
  isbn: z.string().trim().max(20, 'Tối đa 20 ký tự').optional().or(z.literal('')),
  description: z.string().trim().max(5000, 'Tối đa 5000 ký tự').optional().or(z.literal('')),
  imageUrl: z.string().trim().max(500, 'Tối đa 500 ký tự').optional().or(z.literal('')),
  publicationYear: z
    .number()
    .int('Phải là số nguyên')
    .min(1000, 'Năm không hợp lệ')
    .max(2100, 'Năm không hợp lệ')
    .nullable()
    .optional(),
  ageRange: z.string().trim().max(40, 'Tối đa 40 ký tự').optional().or(z.literal('')),
})

export const adminUserSchema = z.object({
  email: z.string().min(1, 'Vui lòng nhập email').regex(emailRegex, 'Email không hợp lệ'),
  fullName: z.string().trim().min(1, 'Vui lòng nhập họ tên').max(120),
  password: z
    .string()
    .min(8, 'Mật khẩu tối thiểu 8 ký tự')
    .max(72, 'Tối đa 72 ký tự')
    .regex(passwordRegex, passwordMessage),
  phone: optionalPhone,
  roleCode: z.string().min(1, 'Chọn vai trò'),
})

export type FieldErrors = Record<string, string>

/** Chạy safeParse và trả fieldErrors dạng Record<field, message>. */
export function collectFieldErrors<T>(
  schema: z.ZodType<T>,
  values: unknown,
): { success: true; data: T } | { success: false; errors: FieldErrors } {
  const result = schema.safeParse(values)
  if (result.success) return { success: true, data: result.data }
  const errors: FieldErrors = {}
  for (const issue of result.error.issues) {
    const key = issue.path.length > 0 ? String(issue.path[0]) : '_form'
    if (!errors[key]) errors[key] = issue.message
  }
  return { success: false, errors }
}
