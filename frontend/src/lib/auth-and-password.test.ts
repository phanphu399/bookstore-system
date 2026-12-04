import assert from 'node:assert/strict'
import { describe, it } from 'node:test'
import { ADMIN_HOME, homeAfterLogin, isAdminUser } from './auth-redirect.ts'
import { confirmMatchRatio, passwordStrength } from './password.ts'

describe('auth-redirect', () => {
  it('nhận diện đúng vai trò ADMIN và đích đến mặc định sau đăng nhập', () => {
    assert.equal(isAdminUser(null), false)
    assert.equal(isAdminUser({ roles: ['CUSTOMER'] }), false)
    assert.equal(isAdminUser({ roles: ['ADMIN'] }), true)

    assert.equal(homeAfterLogin({ roles: ['ADMIN'] }), ADMIN_HOME)
    assert.equal(homeAfterLogin({ roles: ['CUSTOMER'] }), '/')
    assert.equal(homeAfterLogin({ roles: ['ADMIN'] }, '/admin/orders'), '/admin/orders')
    assert.equal(homeAfterLogin({ roles: ['ADMIN'] }, '/login'), ADMIN_HOME)
    assert.equal(homeAfterLogin({ roles: ['ADMIN'] }, '/'), ADMIN_HOME)
  })
})

describe('password utilities', () => {
  it('đánh giá độ mạnh và chính sách mật khẩu đúng quy định', () => {
    const weak = passwordStrength('abc')
    assert.equal(weak.passed, false)
    assert.equal(weak.score, 1)
    assert.ok(weak.suggestions.length >= 3)

    const valid = passwordStrength('Password1')
    assert.equal(valid.passed, true)
    assert.equal(valid.score, 4)

    const strong = passwordStrength('Password1!')
    assert.equal(strong.passed, true)
    assert.equal(strong.score, 5)
    assert.equal(strong.label, 'Mạnh')
  })

  it('tính tỷ lệ khớp mật khẩu xác nhận trong đoạn 0..1', () => {
    assert.equal(confirmMatchRatio('', 'abc'), 0)
    assert.equal(confirmMatchRatio('Abcd1234', 'Abcd1234'), 1)
    assert.equal(confirmMatchRatio('Abcd', 'Abxx'), 0.5)
  })
})
