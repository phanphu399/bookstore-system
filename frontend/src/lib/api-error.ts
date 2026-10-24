import type { ApiError } from '@/types/api.ts'
import type { FieldErrors } from '@/lib/validation.ts'
import { toApiError } from '@/api/client.ts'

/** Kiểm tra lỗi chuẩn ApiError trả về từ backend (docs 07 §9). */
export function isApiError(err: unknown): err is ApiError {
  return (
    typeof err === 'object' &&
    err !== null &&
    'requestId' in err &&
    'status' in err &&
    'message' in err
  )
}

/** Chuyển fieldErrors của backend thành Record<field, message> cho form. */
export function fieldErrorsFrom(error: unknown): FieldErrors {
  const errors: FieldErrors = {}
  for (const item of toApiError(error).fieldErrors ?? []) {
    if (!errors[item.field]) errors[item.field] = item.message
  }
  return errors
}