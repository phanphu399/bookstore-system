import assert from 'node:assert/strict'
import { describe, it } from 'node:test'
import {
  bookSchema,
  checkoutSchema,
  collectFieldErrors,
  loginSchema,
  registerSchema,
  reviewSchema,
} from './validation.ts'

describe('validation schemas & collectFieldErrors', () => {
  it('chấp nhận dữ liệu đăng nhập hợp lệ và báo lỗi khi thiếu trường', () => {
    const ok = collectFieldErrors(loginSchema, { email: 'admin', password: '123' })
    assert.equal(ok.success, true)

    const bad = collectFieldErrors(loginSchema, { email: '', password: '' })
    assert.equal(bad.success, false)
    if (!bad.success) {
      assert.ok(bad.errors.email)
      assert.ok(bad.errors.password)
    }
  })

  it('kiểm tra đăng ký: mật khẩu yếu, OTP sai độ dài và xác nhận không khớp', () => {
    const bad = collectFieldErrors(registerSchema, {
      fullName: 'Nguyễn Văn A',
      email: 'invalid-email',
      phone: '0123',
      password: 'weak',
      confirmPassword: 'different',
      otpCode: '12ab',
    })
    assert.equal(bad.success, false)
    if (!bad.success) {
      assert.ok(bad.errors.email)
      assert.ok(bad.errors.phone)
      assert.ok(bad.errors.password)
      assert.ok(bad.errors.confirmPassword)
      assert.ok(bad.errors.otpCode)
    }

    const ok = collectFieldErrors(registerSchema, {
      fullName: 'Nguyễn Văn A',
      email: 'user@example.com',
      phone: '0912345678',
      password: 'Password1',
      confirmPassword: 'Password1',
      otpCode: '123456',
    })
    assert.equal(ok.success, true)
  })

  it('kiểm tra checkout khách vãng lai: SĐT Việt Nam và email tuỳ chọn', () => {
    const ok = collectFieldErrors(checkoutSchema, {
      shippingName: 'Trần Thị B',
      shippingPhone: '+84987654321',
      shippingAddress: '123 Đường 3/2, Cần Thơ',
      email: '',
      note: 'Giao giờ hành chính',
    })
    assert.equal(ok.success, true)

    const bad = collectFieldErrors(checkoutSchema, {
      shippingName: 'Trần Thị B',
      shippingPhone: '02923888999',
      shippingAddress: 'Cần Thơ',
      email: 'not-an-email',
    })
    assert.equal(bad.success, false)
    if (!bad.success) {
      assert.ok(bad.errors.shippingPhone)
      assert.ok(bad.errors.email)
    }
  })

  it('chặn giá âm, số lượng lẻ ở bookSchema và số sao ngoài 1..5 ở reviewSchema', () => {
    const badBook = collectFieldErrors(bookSchema, {
      title: 'Sách test',
      price: -1000,
      quantity: 1.5,
    })
    assert.equal(badBook.success, false)
    if (!badBook.success) {
      assert.ok(badBook.errors.price)
      assert.ok(badBook.errors.quantity)
    }

    const badReview = collectFieldErrors(reviewSchema, { rating: 6 })
    assert.equal(badReview.success, false)
    if (!badReview.success) {
      assert.ok(badReview.errors.rating)
    }
  })
})
