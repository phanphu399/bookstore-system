import assert from 'node:assert/strict'
import { describe, it } from 'node:test'
import { calcFeaturedBookPricing, matchesVoucherScopes } from './featured-pricing.ts'
import type { PublicVoucherResponse } from '../../types/voucher.ts'

function baseVoucher(overrides: Partial<PublicVoucherResponse> = {}): PublicVoucherResponse {
  return {
    id: 'v-1',
    code: 'FLASH50',
    type: 'PERCENT',
    value: 50,
    minOrder: 0,
    maxDiscount: null,
    valueLabel: '50%',
    tiers: null,
    startsAt: '2026-01-01T00:00:00Z',
    expiresAt: '2026-12-31T23:59:59Z',
    featuredLabel: 'Flash Sale',
    daysLeft: 10,
    claimable: false,
    firstOrderOnly: false,
    scopes: [],
    ...overrides,
  }
}

describe('calcFeaturedBookPricing', () => {
  it('áp dụng đủ % khi không vượt trần maxDiscount', () => {
    const voucher = baseVoucher({ value: 50, maxDiscount: 30_000 })
    const pricing = calcFeaturedBookPricing({ id: 'b-1', price: 50_000 }, voucher)

    assert.ok(pricing)
    assert.equal(pricing.discountAmount, 25_000)
    assert.equal(pricing.salePrice, 25_000)
    assert.equal(pricing.isCapped, false)
    assert.equal(pricing.badgeLabel, '-50%')
  })

  it('chặn trần maxDiscount và hiển thị % giảm thực tế trên thẻ sách', () => {
    const voucher = baseVoucher({ value: 50, maxDiscount: 30_000 })
    const pricing = calcFeaturedBookPricing({ id: 'b-1', price: 200_000 }, voucher)

    assert.ok(pricing)
    assert.equal(pricing.discountAmount, 30_000)
    assert.equal(pricing.salePrice, 170_000)
    assert.equal(pricing.isCapped, true)
    assert.equal(pricing.effectivePercent, 15)
    assert.equal(pricing.badgeLabel, '-15%')
  })

  it('trả null khi sách chưa đạt đơn tối thiểu minOrder', () => {
    const voucher = baseVoucher({ value: 20, minOrder: 150_000 })
    const pricing = calcFeaturedBookPricing({ id: 'b-1', price: 120_000 }, voucher)
    assert.equal(pricing, null)
  })

  it('kiểm tra đúng phạm vi BOOK / CATEGORY / AUTHOR', () => {
    const voucher = baseVoucher({
      scopes: [{ type: 'CATEGORY', targetId: 'cat-it' }],
    })
    assert.equal(
      matchesVoucherScopes({ id: 'b-1', price: 100_000, category: { id: 'cat-it' } }, voucher.scopes),
      true,
    )
    assert.equal(
      calcFeaturedBookPricing({ id: 'b-2', price: 100_000, category: { id: 'cat-other' } }, voucher),
      null,
    )
  })

  it('bỏ qua voucher không phải PERCENT', () => {
    const voucher = baseVoucher({ type: 'FIXED', value: 30_000 })
    assert.equal(calcFeaturedBookPricing({ id: 'b-1', price: 100_000 }, voucher), null)
  })
})
