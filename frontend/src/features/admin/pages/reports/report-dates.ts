import type { ReportGranularity } from '@/types/report.ts'

/** Múi giờ chuẩn của backend (`ReportService.ZONE`). */
export const REPORT_TIMEZONE = 'Asia/Ho_Chi_Minh'

/** Giới hạn khoảng ngày của backend (`ReportService.MAX_RANGE_DAYS`). */
export const MAX_REPORT_RANGE_DAYS = 1831

const ISO_DATE_RE = /^\d{4}-\d{2}-\d{2}$/

const vnDateFormatter = new Intl.DateTimeFormat('en-CA', {
  timeZone: REPORT_TIMEZONE,
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
})

/** Trả về ngày hiện tại (YYYY-MM-DD) theo múi giờ Asia/Ho_Chi_Minh. */
export function todayInVietnam(now: Date = new Date()): string {
  return vnDateFormatter.format(now)
}

/** Kiểm tra chuỗi YYYY-MM-DD có phải ngày lịch hợp lệ hay không. */
export function isValidIsoDate(value: string): boolean {
  if (!ISO_DATE_RE.test(value)) {
    return false
  }
  const [y, m, d] = value.split('-').map(Number)
  const utc = new Date(Date.UTC(y, m - 1, d))
  return (
    utc.getUTCFullYear() === y &&
    utc.getUTCMonth() === m - 1 &&
    utc.getUTCDate() === d
  )
}

/** Cộng/trừ số ngày trên lịch thuần (không lệch DST hay múi giờ trình duyệt). */
export function addDays(isoDate: string, delta: number): string {
  if (!isValidIsoDate(isoDate)) {
    return isoDate
  }
  const [y, m, d] = isoDate.split('-').map(Number)
  const utc = new Date(Date.UTC(y, m - 1, d + delta))
  const year = utc.getUTCFullYear()
  const month = `${utc.getUTCMonth() + 1}`.padStart(2, '0')
  const day = `${utc.getUTCDate()}`.padStart(2, '0')
  return `${year}-${month}-${day}`
}

/** Ngày đầu tháng của tháng hiện tại theo Asia/Ho_Chi_Minh. */
export function startOfMonthInVietnam(today: string = todayInVietnam()): string {
  return `${today.slice(0, 7)}-01`
}

/** Số ngày giữa hai mốc YYYY-MM-DD (bao gồm cả ngày đầu và ngày cuối). */
export function diffDaysInclusive(from: string, to: string): number {
  if (!isValidIsoDate(from) || !isValidIsoDate(to)) {
    return 0
  }
  const [fy, fm, fd] = from.split('-').map(Number)
  const [ty, tm, td] = to.split('-').map(Number)
  const fromMs = Date.UTC(fy, fm - 1, fd)
  const toMs = Date.UTC(ty, tm - 1, td)
  return Math.floor((toMs - fromMs) / 86_400_000) + 1
}

/**
 * Khoảng kỳ liền trước có cùng số ngày, khớp chính xác phép tính của `ReportService.compare`.
 */
export function previousPeriod(
  from: string,
  to: string,
): { from: string; to: string; days: number } | null {
  const days = diffDaysInclusive(from, to)
  if (days < 1) {
    return null
  }
  const prevTo = addDays(from, -1)
  const prevFrom = addDays(from, -days)
  return { from: prevFrom, to: prevTo, days }
}

/** Kiểm tra khoảng ngày có bao gồm hôm nay (theo giờ Việt Nam) hay không. */
export function periodIncludesToday(
  from: string,
  to: string,
  today: string = todayInVietnam(),
): boolean {
  if (!isValidIsoDate(from) || !isValidIsoDate(to)) {
    return false
  }
  return from <= today && to >= today
}

export interface DateRangeValidation {
  valid: boolean
  fromError?: string
  toError?: string
  rangeError?: string
}

/** Kiểm tra khoảng ngày hợp lệ và nằm trong giới hạn backend. */
export function validateDateRange(from: string, to: string): DateRangeValidation {
  let fromError: string | undefined
  let toError: string | undefined

  if (!from) {
    fromError = 'Vui lòng nhập ngày bắt đầu.'
  } else if (!isValidIsoDate(from)) {
    fromError = 'Ngày bắt đầu không hợp lệ (định dạng YYYY-MM-DD).'
  }

  if (!to) {
    toError = 'Vui lòng nhập ngày kết thúc.'
  } else if (!isValidIsoDate(to)) {
    toError = 'Ngày kết thúc không hợp lệ (định dạng YYYY-MM-DD).'
  }

  if (fromError || toError) {
    return { valid: false, fromError, toError }
  }

  if (from > to) {
    return {
      valid: false,
      fromError: 'Ngày bắt đầu phải trước hoặc bằng ngày kết thúc.',
      rangeError: 'Ngày bắt đầu không được sau ngày kết thúc.',
    }
  }

  // Backend kiểm tra `ChronoUnit.DAYS.between(from, to) > MAX_RANGE_DAYS`.
  const spanDays = diffDaysInclusive(from, to) - 1
  if (spanDays > MAX_REPORT_RANGE_DAYS) {
    return {
      valid: false,
      rangeError: `Khoảng thời gian tối đa ${Math.floor(MAX_REPORT_RANGE_DAYS / 30)} tháng (${MAX_REPORT_RANGE_DAYS + 1} ngày).`,
    }
  }

  return { valid: true }
}

/** Định dạng YYYY-MM-DD sang dd/MM/yyyy cho người dùng Việt Nam. */
export function formatDateVi(isoDate: string): string {
  if (!isValidIsoDate(isoDate)) {
    return isoDate
  }
  const [y, m, d] = isoDate.split('-')
  return `${d}/${m}/${y}`
}

/** Định dạng nhãn trục X theo độ mịn thời gian. */
export function formatBucketLabel(bucket: string, granularity: ReportGranularity): string {
  if (!bucket) {
    return ''
  }
  if (!isValidIsoDate(bucket)) {
    return bucket
  }
  const [y, m, d] = bucket.split('-')
  switch (granularity) {
    case 'DAY':
    case 'WEEK':
      return `${d}/${m}`
    case 'MONTH':
      return `${m}/${y}`
    case 'QUARTER': {
      const monthNum = Number(m)
      const q = Math.floor((monthNum - 1) / 3) + 1
      return `Q${q}/${y}`
    }
    case 'YEAR':
      return y
    default:
      return `${d}/${m}/${y}`
  }
}

export interface DateRangePreset {
  id: string
  label: string
  getRange: (today?: string) => { from: string; to: string }
}

export const PRIMARY_DATE_PRESETS: DateRangePreset[] = [
  {
    id: 'today',
    label: 'Hôm nay',
    getRange: (today = todayInVietnam()) => ({ from: today, to: today }),
  },
  {
    id: '7d',
    label: '7 ngày gần nhất',
    getRange: (today = todayInVietnam()) => ({ from: addDays(today, -6), to: today }),
  },
  {
    id: '30d',
    label: '30 ngày gần nhất',
    getRange: (today = todayInVietnam()) => ({ from: addDays(today, -29), to: today }),
  },
  {
    id: 'this_month',
    label: 'Tháng này',
    getRange: (today = todayInVietnam()) => ({
      from: startOfMonthInVietnam(today),
      to: today,
    }),
  },
]

export const SECONDARY_DATE_PRESETS: DateRangePreset[] = [
  {
    id: '90d',
    label: '90 ngày gần nhất',
    getRange: (today = todayInVietnam()) => ({ from: addDays(today, -89), to: today }),
  },
  {
    id: '12m',
    label: '12 tháng gần nhất',
    getRange: (today = todayInVietnam()) => ({ from: addDays(today, -364), to: today }),
  },
]

export const ALL_DATE_PRESETS: DateRangePreset[] = [
  ...PRIMARY_DATE_PRESETS,
  ...SECONDARY_DATE_PRESETS,
]

export function detectActivePreset(
  from: string,
  to: string,
  today: string = todayInVietnam(),
): string {
  const match = ALL_DATE_PRESETS.find((preset) => {
    const range = preset.getRange(today)
    return range.from === from && range.to === to
  })
  return match?.id ?? 'custom'
}
