import assert from 'node:assert/strict'
import { describe, it } from 'node:test'
import type { ReportDatasetCatalog, ReportQueryRequest } from '@/types/report.ts'
import {
  addDays,
  diffDaysInclusive,
  periodIncludesToday,
  previousPeriod,
  PRIMARY_DATE_PRESETS,
  startOfMonthInVietnam,
  validateDateRange,
} from './report-dates.ts'
import {
  computeComparisonDisplay,
  isRequestEqual,
  sanitizeRequestForDataset,
} from './report-metrics.ts'
import {
  buildDailyRevenuePoints,
  peakDailyRevenue,
} from './report-daily.ts'
import { formatCompactReportValue } from './report-format.ts'
import {
  buildPieSlices,
  PIE_OTHER_LABEL,
  pieSharePercent,
} from './report-pie.ts'

describe('report-dates', () => {
  it('computes inclusive days and previous period accurately', () => {
    assert.equal(diffDaysInclusive('2026-11-21', '2026-11-21'), 1)
    assert.equal(diffDaysInclusive('2026-11-15', '2026-11-21'), 7)

    assert.deepEqual(previousPeriod('2026-11-21', '2026-11-21'), {
      from: '2026-11-20',
      to: '2026-11-20',
      days: 1,
    })

    assert.deepEqual(previousPeriod('2026-11-01', '2026-11-30'), {
      from: '2026-10-02',
      to: '2026-10-31',
      days: 30,
    })
  })

  it('computes presets consistently without browser timezone drift', () => {
    const today = '2026-11-21'
    assert.equal(startOfMonthInVietnam(today), '2026-11-01')
    assert.equal(addDays('2026-03-01', -1), '2026-02-28')

    const todayPreset = PRIMARY_DATE_PRESETS.find((p) => p.id === 'today')!
    assert.deepEqual(todayPreset.getRange(today), { from: '2026-11-21', to: '2026-11-21' })

    const monthPreset = PRIMARY_DATE_PRESETS.find((p) => p.id === 'this_month')!
    assert.deepEqual(monthPreset.getRange(today), { from: '2026-11-01', to: '2026-11-21' })
  })

  it('validates missing, invalid, reversed, and oversized date ranges', () => {
    assert.equal(validateDateRange('', '2026-11-21').valid, false)
    assert.equal(validateDateRange('2026-02-30', '2026-03-01').valid, false)
    assert.equal(validateDateRange('2026-11-22', '2026-11-21').valid, false)
    assert.equal(validateDateRange('2020-01-01', '2026-11-21').valid, false)
    assert.equal(validateDateRange('2026-11-01', '2026-11-21').valid, true)
  })

  it('detects whether period includes today', () => {
    assert.equal(periodIncludesToday('2026-11-01', '2026-11-21', '2026-11-21'), true)
    assert.equal(periodIncludesToday('2026-11-01', '2026-11-20', '2026-11-21'), false)
  })
})

describe('report-metrics & draft/applied helpers', () => {
  it('handles current = previous = 0 as unchanged', () => {
    const res = computeComparisonDisplay({
      key: 'netRevenue',
      label: 'Doanh thu',
      format: 'currency',
      current: 0,
      previous: 0,
      changePercent: null,
    })
    assert.equal(res.status, 'unchanged')
    assert.equal(res.tone, 'neutral')
    assert.equal(res.primaryText, 'Không thay đổi')
  })

  it('handles previous = 0 without Infinity/NaN or fake +100%', () => {
    const res = computeComparisonDisplay({
      key: 'orders',
      label: 'Số đơn',
      format: 'count',
      current: 15,
      previous: 0,
      changePercent: null,
    })
    assert.equal(res.status, 'new_activity')
    assert.equal(res.tone, 'favorable')
    assert.equal(res.primaryText, '+15')
    assert.match(res.secondaryText, /Kỳ trước bằng 0/)
  })

  it('uses metric polarity so cancelledOrders increase is unfavorable', () => {
    const up = computeComparisonDisplay({
      key: 'cancelledOrders',
      label: 'Số đơn huỷ',
      format: 'count',
      current: 10,
      previous: 5,
      changePercent: 100,
    })
    assert.equal(up.tone, 'unfavorable')

    const down = computeComparisonDisplay({
      key: 'cancelledOrders',
      label: 'Số đơn huỷ',
      format: 'count',
      current: 2,
      previous: 5,
      changePercent: -60,
    })
    assert.equal(down.tone, 'favorable')
  })

  it('uses percentage points (điểm %) for percent metrics', () => {
    const res = computeComparisonDisplay({
      key: 'discountRate',
      label: 'Tỉ lệ chiết khấu',
      format: 'percent',
      current: 12.5,
      previous: 10,
      changePercent: 25,
    })
    assert.equal(res.tone, 'neutral')
    assert.match(res.primaryText, /điểm %/)
  })

  it('sanitizes invalid dimensions, metrics, filters, and sortMetric on dataset switch', () => {
    const inventoryCatalog: ReportDatasetCatalog = {
      key: 'inventory',
      label: 'Kho & danh mục sách',
      dimensions: [{ key: 'category', label: 'Danh mục', type: 'STRING' }],
      metrics: [{ key: 'books', label: 'Số cuốn sách', format: 'count', type: 'NUMBER' }],
      filters: [{ key: 'category', label: 'Danh mục', type: 'STRING' }],
      defaultDimensions: [],
      defaultMetrics: ['books'],
    }
    const dirty: ReportQueryRequest = {
      dataset: 'sales',
      from: '2026-11-01',
      to: '2026-11-21',
      granularity: 'DAY',
      dimensions: ['status', 'category'],
      metrics: ['netRevenue'],
      filterGroups: [
        {
          operator: 'AND',
          filters: [
            { field: 'status', operator: 'EQ', values: ['CANCELLED'] },
            { field: 'category', operator: 'EQ', values: ['Văn học'] },
          ],
        },
      ],
      sortMetric: 'netRevenue',
    }
    const clean = sanitizeRequestForDataset(dirty, inventoryCatalog)
    assert.equal(clean.dataset, 'inventory')
    assert.deepEqual(clean.dimensions, ['category'])
    assert.deepEqual(clean.metrics, ['books'])
    assert.equal(clean.filterGroups.length, 1)
    assert.deepEqual(clean.filterGroups[0].filters.map((f) => f.field), ['category'])
    assert.equal(clean.sortMetric, undefined)
  })

  it('detects draft vs applied equality accurately', () => {
    const a: ReportQueryRequest = {
      dataset: 'sales',
      from: '2026-11-01',
      to: '2026-11-21',
      granularity: 'DAY',
      dimensions: [],
      metrics: ['netRevenue', 'orders'],
      filterGroups: [],
      compare: true,
    }
    const b: ReportQueryRequest = { ...a }
    assert.equal(isRequestEqual(a, b), true)
    assert.equal(isRequestEqual(a, { ...a, compare: false }), false)
  })
})

describe('report-pie — dữ liệu biểu đồ tròn', () => {
  it('gộp các nhóm bị cắt thành "Khác" bằng hiệu số với tổng toàn kỳ', () => {
    const slices = buildPieSlices({
      rows: [
        { status: 'DELIVERED', orders: 60 },
        { status: 'CONFIRMED', orders: 30 },
        { status: null, orders: 10 },
      ],
      dimension: 'status',
      metric: 'orders',
      total: 120,
      truncated: true,
    })

    assert.deepEqual(slices, [
      { name: 'DELIVERED', value: 60 },
      { name: 'CONFIRMED', value: 30 },
      { name: '(Chưa xác định)', value: 10 },
      { name: PIE_OTHER_LABEL, value: 20 },
    ])
  })

  it('không bịa nhóm "Khác" khi tổng không khớp hoặc dữ liệu không bị cắt', () => {
    const rows = [{ category: 'Văn học', revenue: 100 }]
    assert.equal(
      buildPieSlices({ rows, dimension: 'category', metric: 'revenue', total: 100, truncated: false }).length,
      1,
    )
    assert.equal(
      buildPieSlices({ rows, dimension: 'category', metric: 'revenue', total: 50, truncated: true }).length,
      1,
    )
  })

  it('bỏ qua giá trị không dương và không chia tỷ lệ khi tổng bằng 0', () => {
    const slices = buildPieSlices({
      rows: [
        { status: 'A', orders: 0 },
        { status: 'B', orders: -5 },
        { status: 'C', orders: 4 },
      ],
      dimension: 'status',
      metric: 'orders',
      total: 10,
      truncated: false,
    })

    assert.deepEqual(slices, [{ name: 'C', value: 4 }])
    assert.equal(pieSharePercent(4, 10), 40)
    assert.equal(pieSharePercent(4, 0), null)
  })
})

describe('report-daily — doanh thu theo ngày', () => {
  it('lấp ngày trống bằng 0 và bỏ bucket không hợp lệ', () => {
    const points = buildDailyRevenuePoints(
      [
        { bucket: '2026-11-01', netRevenue: 100 },
        { bucket: 'không-phải-ngày', netRevenue: 999 },
        { bucket: '2026-11-03', netRevenue: null },
      ],
      'netRevenue',
    )

    assert.deepEqual(points, [
      { bucket: '2026-11-01', value: 100 },
      { bucket: '2026-11-02', value: 0 },
      { bucket: '2026-11-03', value: 0 },
    ])
    assert.deepEqual(peakDailyRevenue(points), { bucket: '2026-11-01', value: 100 })
  })

  it('trả về rỗng khi không có bucket ngày nào', () => {
    assert.deepEqual(buildDailyRevenuePoints([{ bucket: 'NONE', orders: 3 }], 'orders'), [])
    assert.deepEqual(buildDailyRevenuePoints([], 'orders'), [])
  })

  it('rút gọn số trên trục biểu đồ', () => {
    assert.equal(formatCompactReportValue(1_500, 'currency'), '1,5k')
    assert.match(formatCompactReportValue(2_500_000, 'currency'), /2,5\s?tr/)
    assert.equal(formatCompactReportValue(40, 'percent'), '40%')
  })
})
