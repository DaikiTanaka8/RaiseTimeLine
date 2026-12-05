import { describe, expect, it } from 'vitest'
import { formatAbsolute, formatDate, formatRelative } from './date.js'

// テストは日本時間（Asia/Tokyo. vitest.config.js）で実行する. API の日時は UTC（R13）
const NOW = Date.parse('2026-11-24T12:00:00Z') // 日本時間 2026/11/24 21:00
const before = (seconds) => new Date(NOW - seconds * 1000).toISOString()

describe('formatRelative（一覧の相対時刻）の境界値', () => {
  it.each([
    [0, 'たった今'],
    [59, 'たった今'],
    [60, '1分前'],
    [3599, '59分前'],
    [3600, '1時間前'],
    [86399, '23時間前'],
    [86400, '1日前'],
    [86400 * 7 - 1, '6日前'],
    [86400 * 7, '11月17日'],
  ])('%i 秒前 → %s', (seconds, expected) => {
    expect(formatRelative(before(seconds), NOW)).toBe(expected)
  })

  it('未来の日時（時計のずれ）は「たった今」', () => {
    expect(formatRelative(before(-30), NOW)).toBe('たった今')
  })

  it('前の年なら年も表示する', () => {
    expect(formatRelative('2025-11-24T03:00:00Z', NOW)).toBe('2025年11月24日')
  })

  it('年の判定はブラウザのタイムゾーンで行う（UTC では前年でも日本時間では今年）', () => {
    const now = Date.parse('2026-03-01T00:00:00Z')
    expect(formatRelative('2025-12-31T15:00:00Z', now)).toBe('1月1日')
  })

  it('now を省略すると現在時刻を使う', () => {
    expect(formatRelative(new Date().toISOString())).toBe('たった今')
  })
})

describe('formatAbsolute（日時）', () => {
  it('UTC を日本時間にして 2 桁でそろえる', () => {
    expect(formatAbsolute('2026-01-02T00:03:04Z')).toBe('2026/01/02 09:03')
  })

  it('秒まで表示できる（投稿詳細. F08）', () => {
    expect(formatAbsolute('2026-01-02T00:03:04Z', true)).toBe('2026/01/02 09:03:04')
  })
})

describe('formatDate（登録日. F03）', () => {
  it('UTC の前日でも日本時間の日付で表示する', () => {
    expect(formatDate('2026-11-23T15:30:00Z')).toBe('2026年11月24日')
  })
})
