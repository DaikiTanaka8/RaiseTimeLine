import { describe, expect, it } from 'vitest'
import { AVATAR_PALETTE, avatarColors, avatarInitial } from './avatar.js'
import { appendUnique } from './list.js'
import { normalizeQuery } from './search.js'
import { isSameHandle, profilePath } from './user.js'

describe('isSameHandle（handle は大文字小文字を区別しない. R12）', () => {
  it.each([
    ['alice', 'alice', true],
    ['Alice', 'aLICE', true],
    ['alice', 'alice2', false],
  ])('%s と %s → %s', (a, b, expected) => {
    expect(isSameHandle(a, b)).toBe(expected)
  })
})

describe('profilePath', () => {
  it('プロフィールの URL. handle は URL 用にエンコードする', () => {
    expect(profilePath('alice')).toBe('/users/alice')
    expect(profilePath('a/b?c')).toBe('/users/a%2Fb%3Fc')
  })
})

describe('normalizeQuery（検索語の正規化. F15）', () => {
  it.each([
    ['tanaka', 'tanaka'],
    ['  tanaka  ', 'tanaka'],
    ['@tanaka', 'tanaka'],
    ['@ tanaka', 'tanaka'],
    ['@@tanaka', '@tanaka'],
    ['ta@naka', 'ta@naka'],
    ['@', ''],
    ['', ''],
  ])('%j → %j', (input, expected) => {
    expect(normalizeQuery(input)).toBe(expected)
  })
})

describe('appendUnique', () => {
  it('既にある id は足さず、順番を保って後ろにつなげる', () => {
    expect(appendUnique([{ id: 1 }, { id: 2 }], [{ id: 2 }, { id: 3 }])).toEqual([
      { id: 1 },
      { id: 2 },
      { id: 3 },
    ])
  })

  it('空の一覧にもつなげられる', () => {
    expect(appendUnique([], [{ id: 1 }])).toEqual([{ id: 1 }])
  })
})

describe('既定アイコン', () => {
  it('同じ handle は大文字小文字に関係なく同じ色', () => {
    expect(avatarColors('Alice')).toEqual(avatarColors('alice'))
    expect(AVATAR_PALETTE).toContainEqual(avatarColors('alice'))
  })

  it('handle がなくても色を返す', () => {
    expect(AVATAR_PALETTE).toContainEqual(avatarColors(undefined))
  })

  it('色は 8 種類から handle によって振り分ける', () => {
    const colors = new Set(Array.from({ length: 50 }, (_, i) => avatarColors(`user${i}`).join()))
    expect(colors.size).toBeGreaterThan(1)
  })

  it.each([
    ['アリス', 'ア'],
    ['  bob', 'b'],
    ['😀スマイル', '😀'],
    ['', '?'],
    [null, '?'],
  ])('%j の頭文字は %j', (name, expected) => {
    expect(avatarInitial(name)).toBe(expected)
  })
})
