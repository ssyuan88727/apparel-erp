import dayjs from 'dayjs'
import utc from 'dayjs/plugin/utc'
import timezone from 'dayjs/plugin/timezone'

dayjs.extend(utc)
dayjs.extend(timezone)

const TAIPEI_TZ = 'Asia/Taipei'

export function formatCurrency(value: number | null | undefined, digits = 0): string {
  if (value === null || value === undefined || Number.isNaN(value)) {
    return '—'
  }
  const absFormatted = Math.abs(value).toLocaleString('zh-TW', {
    minimumFractionDigits: digits,
    maximumFractionDigits: digits,
  })
  return value < 0 ? `-NT$ ${absFormatted}` : `NT$ ${absFormatted}`
}

export function formatNumber(value: number | null | undefined, digits = 0): string {
  if (value === null || value === undefined || Number.isNaN(value)) {
    return '—'
  }
  return value.toLocaleString('zh-TW', {
    minimumFractionDigits: digits,
    maximumFractionDigits: digits,
  })
}

export function formatUnitCost(value: number | null | undefined): string {
  if (value === null || value === undefined || Number.isNaN(value)) {
    return '—'
  }
  return value.toLocaleString('zh-TW', {
    minimumFractionDigits: 4,
    maximumFractionDigits: 4,
  })
}

export function formatDateTime(isoString: string | null | undefined): string {
  if (!isoString) return '—'
  const parsed = dayjs(isoString)
  if (!parsed.isValid()) return isoString
  return parsed.tz(TAIPEI_TZ).format('YYYY-MM-DD HH:mm')
}

export function formatDate(isoString: string | null | undefined): string {
  if (!isoString) return '—'
  const parsed = dayjs(isoString)
  if (!parsed.isValid()) return isoString
  return parsed.tz(TAIPEI_TZ).format('YYYY-MM-DD')
}

export function getTodayTaipeiDate(): string {
  return dayjs().tz(TAIPEI_TZ).format('YYYY-MM-DD')
}

export function toTaipeiOffsetDateTime(dateStr: string): string {
  return dayjs.tz(`${dateStr} 00:00:00`, TAIPEI_TZ).format('YYYY-MM-DDTHH:mm:ssZ')
}
