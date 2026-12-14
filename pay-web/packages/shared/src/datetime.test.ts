import { describe, expect, it } from 'vitest'
import { formatDate, formatDateTime } from './datetime'

describe('datetime', () => {
  it('按 Asia/Shanghai 展示带时区时间', () => {
    expect(formatDateTime('2026-11-26T02:00:00Z')).toBe('2026-11-26 10:00:00')
    expect(formatDateTime('2026-11-26T10:00:00+08:00')).toBe('2026-11-26 10:00:00')
  })

  it('无时区字符串原样返回，不猜测本地时间', () => {
    expect(formatDateTime('2026-11-26 10:00:00')).toBe('2026-11-26 10:00:00')
  })

  it('仅日期与空值占位', () => {
    expect(formatDate('2026-11-26T02:00:00Z')).toBe('2026-11-26')
    expect(formatDateTime(null)).toBe('—')
  })
})
