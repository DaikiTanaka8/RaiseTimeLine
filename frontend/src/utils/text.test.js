import { describe, expect, it } from 'vitest'
import { cleanText, countChars, truncate } from './text.js'

describe('cleanText（サーバーと同じ正規化. R01）', () => {
  it.each([
    ['  本文  ', '本文'],
    ['a\r\nb', 'a\nb'],
    ['a\rb', 'a\nb'],
    ['\n\n本文\n\n', '本文'],
    ['　全角スペース　', '全角スペース'],
    ['', ''],
  ])('%j → %j', (input, expected) => {
    expect(cleanText(input)).toBe(expected)
  })

  it.each([null, undefined])('%s は空文字', (input) => {
    expect(cleanText(input)).toBe('')
  })

  it('数値は文字列にする', () => {
    expect(cleanText(123)).toBe('123')
  })
})

describe('countChars（コードポイント数. サーバーと同じ数え方）', () => {
  it.each([
    ['abc', 3],
    ['あいう', 3],
    ['😀', 1],
    ['😀😀', 2],
    ['a\r\nb', 3],
    ['  前後の空白は数えない  ', 10],
    ['', 0],
  ])('%j は %i 文字', (input, expected) => {
    expect(countChars(input)).toBe(expected)
  })

  it('絵文字 280 個は 280 文字（JavaScript の length では 560）', () => {
    const text = '😀'.repeat(280)
    expect(text.length).toBe(560)
    expect(countChars(text)).toBe(280)
  })

  it('結合絵文字（ZWJ）はコードポイントの数で数える（サーバーと同じ）', () => {
    expect(countChars('👨‍👩‍👧')).toBe(5)
  })
})

describe('truncate（抜粋）', () => {
  it.each([
    ['abc', 3, 'abc'],
    ['abcd', 3, 'abc…'],
    ['😀😀😀', 2, '😀😀…'],
    ['', 3, ''],
  ])('%j を %i 文字で → %j', (input, n, expected) => {
    expect(truncate(input, n)).toBe(expected)
  })

  it('null は空文字', () => {
    expect(truncate(null, 3)).toBe('')
  })
})
