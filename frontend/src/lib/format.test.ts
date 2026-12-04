import assert from 'node:assert/strict'
import { describe, it } from 'node:test'
import {
  formatCompactVnd,
  formatCurrency,
  formatRelativeTime,
  formatSoldCount,
  getBookSoldCount,
  isOnline,
  numberToVietnameseWords,
  parseServerDateTime,
} from './format.ts'
import { cleanParams } from './params.ts'

describe('format helpers', () => {
  it('định dạng tiền tệ và số lượng bán an toàn với giá trị null/NaN', () => {
    assert.equal(formatCurrency(null), '—')
    assert.equal(formatCurrency(Number.NaN), '—')
    assert.match(formatCurrency(150000), /150[.,]000/)

    assert.equal(formatSoldCount(null), '0')
    assert.equal(formatSoldCount(250), '250')
    assert.equal(formatSoldCount(1200), '1.2k')
    assert.equal(formatSoldCount(15400), '15k')

    assert.equal(getBookSoldCount({}), 0)
    assert.equal(getBookSoldCount({ soldCount: -5 }), 0)
    assert.equal(getBookSoldCount({ soldCount: 42 }), 42)
  })

  it('parseServerDateTime bù Z cho chuỗi không kèm múi giờ', () => {
    const naive = parseServerDateTime('2026-12-04T07:00:00')
    const explicit = parseServerDateTime('2026-12-04T07:00:00Z')
    assert.ok(naive)
    assert.ok(explicit)
    assert.equal(naive.toISOString(), explicit.toISOString())
    assert.equal(parseServerDateTime('not-a-date'), null)
  })

  it('xác định trạng thái online và thời gian tương đối tiếng Việt', () => {
    const now = new Date('2026-12-04T10:00:00Z')
    assert.equal(isOnline('2026-12-04T09:59:00Z', now), true)
    assert.equal(isOnline('2026-12-04T09:55:00Z', now), false)

    assert.equal(formatRelativeTime('2026-12-04T09:59:45Z', now), 'vừa xong')
    assert.equal(formatRelativeTime('2026-12-04T09:55:00Z', now), '5 phút trước')
    assert.equal(formatRelativeTime('2026-12-04T07:00:00Z', now), '3 giờ trước')
    assert.equal(formatRelativeTime('2026-12-02T10:00:00Z', now), '2 ngày trước')
  })

  it('chuyển đổi số tiền sang chữ tiếng Việt và dạng rút gọn', () => {
    assert.equal(numberToVietnameseWords(0), 'Không đồng')
    assert.equal(numberToVietnameseWords(250000), 'Hai trăm năm mươi nghìn đồng')
    assert.equal(numberToVietnameseWords(105), 'Một trăm lẻ năm đồng')

    assert.equal(formatCompactVnd(0), '0 đ')
    assert.equal(formatCompactVnd(250000), '250 Nghìn')
    assert.equal(formatCompactVnd(1500000), '1.5 Triệu')
  })
})

describe('cleanParams', () => {
  it('loại bỏ undefined, null, chuỗi rỗng, mảng rỗng nhưng giữ 0 và false', () => {
    const cleaned = cleanParams({
      q: '',
      page: 0,
      available: false,
      categoryId: undefined,
      authorId: null,
      topics: [],
      levels: ['BEGINNER'],
    })
    assert.deepEqual(cleaned, {
      page: 0,
      available: false,
      levels: ['BEGINNER'],
    })
  })
})
