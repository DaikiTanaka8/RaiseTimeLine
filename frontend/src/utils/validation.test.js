import { describe, expect, it } from 'vitest'
import { validateProfile, validateSignup } from './validation.js'

const valid = { email: 'taro@example.com', password: 'password1', handle: 'taro', displayName: '太郎' }
const errorsOf = (overrides) => validateSignup({ ...valid, ...overrides })

describe('validateSignup（S02 の送信前チェック. F01）', () => {
  it('すべて正しければエラーなし', () => {
    expect(validateSignup(valid)).toEqual({})
  })

  it('すべて空なら 4 項目とも必須エラー', () => {
    expect(validateSignup({ email: ' ', password: '', handle: '', displayName: ' ' })).toEqual({
      email: 'メールアドレスを入力してください',
      password: 'パスワードを入力してください',
      handle: 'IDを入力してください',
      displayName: '表示名を入力してください',
    })
  })

  describe('メールアドレス', () => {
    const emailOfLength = (n) => `${'a'.repeat(n - '@example.com'.length)}@example.com`

    it('254 文字までは有効・255 文字はエラー（境界値）', () => {
      expect(errorsOf({ email: emailOfLength(254) })).toEqual({})
      expect(errorsOf({ email: emailOfLength(255) }).email).toBe('メールアドレスの形式が正しくありません')
    })

    it.each(['taro', 'taro@', '@example.com', 'taro@example', 'ta ro@example.com'])(
      '%j は形式エラー',
      (email) => {
        expect(errorsOf({ email }).email).toBe('メールアドレスの形式が正しくありません')
      },
    )

    it('前後の空白は除いて確かめる', () => {
      expect(errorsOf({ email: '  taro@example.com  ' })).toEqual({})
    })
  })

  describe('パスワード', () => {
    it.each([
      ['pass1234', '8 文字'],
      ['a1' + 'x'.repeat(70), '72 文字'],
      ['a1!"#$%&\'()*+,-./:;<=>?@[\\]^_`{|}~', '記号'],
    ])('%j（%s）は有効', (password) => {
      expect(errorsOf({ password })).toEqual({})
    })

    it.each([
      ['pass123', '7 文字'],
      ['a1' + 'x'.repeat(71), '73 文字'],
      ['password', '数字なし'],
      ['12345678', '英字なし'],
      ['pass 1234', '空白を含む'],
      ['ｐａｓｓ1234', '全角英字'],
    ])('%j（%s）はエラー', (password) => {
      expect(errorsOf({ password }).password).toMatch(/^パスワードは8〜72文字/)
    })
  })

  describe('ID（handle）', () => {
    it.each(['abc', 'abcdefghijklmno', 'A_1', '___'])('%j（3〜15 文字の英数字と _）は有効', (handle) => {
      expect(errorsOf({ handle })).toEqual({})
    })

    it.each(['ab', 'abcdefghijklmnop', 'ta-ro', 'たろう', 'ta ro'])('%j はエラー', (handle) => {
      expect(errorsOf({ handle }).handle).toBe('IDは3〜15文字の半角英数字と_で入力してください')
    })
  })

  describe('表示名', () => {
    it('前後の空白を除いて 30 文字までは有効・31 文字はエラー', () => {
      expect(errorsOf({ displayName: ` ${'あ'.repeat(30)} ` })).toEqual({})
      expect(errorsOf({ displayName: 'あ'.repeat(31) }).displayName).toBe(
        '表示名は30文字以内で入力してください',
      )
    })

    // 既知の不具合: 表示名だけ UTF-16 の長さ（length）で数えているため、絵文字を 2 文字と数えてしまう.
    // サーバー（コードポイント数）・プロフィール編集（countChars）と同じく 30 文字まで通すのが正しい.
    // 修正は別のイシュー（bug）で行う. 直ったら it.fails を it に戻す
    it.fails('絵文字 30 個（30 文字）は有効', () => {
      expect(errorsOf({ displayName: '😀'.repeat(30) })).toEqual({})
    })
  })
})

describe('validateProfile（S06 の送信前チェック. F04）', () => {
  it('表示名 30 文字・自己紹介 160 文字までは有効（絵文字も 1 文字）', () => {
    expect(validateProfile({ displayName: '😀'.repeat(30), bio: '😀'.repeat(160) })).toEqual({})
  })

  it('表示名 31 文字・自己紹介 161 文字はエラー', () => {
    expect(validateProfile({ displayName: 'あ'.repeat(31), bio: 'あ'.repeat(161) })).toEqual({
      displayName: '表示名は30文字以内で入力してください',
      bio: '自己紹介は160文字以内で入力してください',
    })
  })

  it('表示名が空白・改行だけなら必須エラー. 自己紹介は空でよい', () => {
    expect(validateProfile({ displayName: ' \r\n ', bio: '' })).toEqual({
      displayName: '表示名を入力してください',
    })
  })

  it('前後の空白・改行は数えない', () => {
    expect(validateProfile({ displayName: `\n${'あ'.repeat(30)}\n`, bio: '' })).toEqual({})
  })
})
