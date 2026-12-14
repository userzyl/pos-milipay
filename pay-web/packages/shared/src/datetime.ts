/**
 * 时间展示口径（02/12 §1、F10 §6）。
 *
 * 入参必须是 ISO-8601 带时区；无时区字符串不按本地时间猜测，原样返回并告警。
 * 展示统一按 Asia/Shanghai。
 */

export const APP_TIME_ZONE = 'Asia/Shanghai'

const TIMEZONE_SUFFIX = /(?:Z|[+-]\d{2}:\d{2})$/i

function isDevEnvironment(): boolean {
  return typeof process === 'undefined' || process.env['NODE_ENV'] !== 'production'
}

function warnMissingTimezone(value: string): void {
  if (isDevEnvironment()) {
    console.warn(`[shared/datetime] 时间缺少时区，按原样展示：${value}`)
  }
}

interface DateTimeOptions {
  /** 是否输出秒，默认 true。 */
  readonly withSeconds?: boolean
  /** 无值占位，默认 “—”。 */
  readonly placeholder?: string
}

/** 格式化 ISO-8601 带时区时间为 `YYYY-MM-DD HH:mm[:ss]`（Asia/Shanghai）。 */
export function formatDateTime(
  iso: string | null | undefined,
  options: DateTimeOptions = {}
): string {
  const placeholder = options.placeholder ?? '—'
  const value = iso?.trim()
  if (!value) {
    return placeholder
  }
  if (!TIMEZONE_SUFFIX.test(value)) {
    warnMissingTimezone(value)
    return value
  }
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return value
  }
  const parts = new Intl.DateTimeFormat('zh-CN', {
    timeZone: APP_TIME_ZONE,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    ...((options.withSeconds ?? true) ? { second: '2-digit' } : {}),
    hour12: false
  }).formatToParts(date)
  const pick = (type: Intl.DateTimeFormatPartTypes): string =>
    parts.find((part) => part.type === type)?.value ?? ''
  const datePart = `${pick('year')}-${pick('month')}-${pick('day')}`
  const timePart = `${pick('hour')}:${pick('minute')}${
    (options.withSeconds ?? true) ? `:${pick('second')}` : ''
  }`
  return `${datePart} ${timePart}`
}

/** 仅日期展示。 */
export function formatDate(iso: string | null | undefined, placeholder = '—'): string {
  const formatted = formatDateTime(iso, { withSeconds: false, placeholder })
  return formatted === placeholder ? formatted : formatted.slice(0, 10)
}
