import { describe, expect, it } from 'vitest'
import { checkImageFile, MAX_IMAGE_BYTES, uploadErrorMessage } from './imageApi.js'
import { statusOf, toFormErrors } from './errors.js'
import { imageFile } from '../test/factories.js'

const httpError = (status, data) => ({ response: { status, data } })

describe('toFormErrors（共通のエラー形式をフォームの表示に変換する）', () => {
  it('応答がない（通信失敗）なら通信エラーのメッセージ', () => {
    expect(toFormErrors(new Error('Network Error'))).toEqual({
      fields: {},
      message: '通信に失敗しました。時間をおいてもう一度お試しください',
    })
  })

  it('項目エラーがあれば項目ごとに分け、全体のメッセージは出さない', () => {
    const error = httpError(409, {
      code: 'DUPLICATE',
      message: 'メールアドレスとIDは既に使われています',
      fieldErrors: [
        { field: 'email', message: 'このメールアドレスは既に登録されています' },
        { field: 'handle', message: 'このIDは既に使われています' },
      ],
    })

    expect(toFormErrors(error)).toEqual({
      fields: {
        email: 'このメールアドレスは既に登録されています',
        handle: 'このIDは既に使われています',
      },
      message: '',
    })
  })

  it('項目エラーがなければ全体のメッセージ', () => {
    expect(toFormErrors(httpError(401, { message: 'メールアドレスまたはパスワードが違います', fieldErrors: [] })))
      .toEqual({ fields: {}, message: 'メールアドレスまたはパスワードが違います' })
  })

  it('JSON 以外の応答（本文なし）なら既定のメッセージ', () => {
    expect(toFormErrors(httpError(502, '<html>Bad Gateway</html>'))).toEqual({
      fields: {},
      message: 'エラーが発生しました',
    })
    expect(toFormErrors(httpError(500, undefined)).message).toBe('エラーが発生しました')
  })
})

describe('statusOf', () => {
  it('HTTP ステータス. 通信失敗なら undefined', () => {
    expect(statusOf(httpError(404, {}))).toBe(404)
    expect(statusOf(new Error('x'))).toBeUndefined()
    expect(statusOf(undefined)).toBeUndefined()
  })
})

describe('checkImageFile（送信前の画像チェック. F12）', () => {
  it.each(['image/jpeg', 'image/png', 'image/gif', 'image/webp'])('%s は使える', (type) => {
    expect(checkImageFile(imageFile('a', type))).toBe('')
  })

  it.each(['image/svg+xml', 'application/pdf', 'image/bmp', ''])('%j は使えない', (type) => {
    expect(checkImageFile(imageFile('a', type))).toBe('jpeg・png・gif・webp のみ使えます')
  })

  it('5MB ちょうどまでは使え、1 バイトでも超えるとエラー（境界値）', () => {
    expect(checkImageFile({ type: 'image/png', size: MAX_IMAGE_BYTES })).toBe('')
    expect(checkImageFile({ type: 'image/png', size: MAX_IMAGE_BYTES + 1 })).toBe(
      '画像は5MB以下にしてください',
    )
  })
})

describe('uploadErrorMessage', () => {
  it('413 は本文が JSON でなくてもサイズのメッセージ', () => {
    expect(uploadErrorMessage(httpError(413, '<html>'))).toBe('画像は5MB以下にしてください')
  })

  it('それ以外はサーバーのメッセージ', () => {
    expect(uploadErrorMessage(httpError(415, { message: 'jpeg・png・gif・webp のみ使えます' }))).toBe(
      'jpeg・png・gif・webp のみ使えます',
    )
  })

  it('項目エラーだけで全体のメッセージがなければ既定のメッセージ', () => {
    expect(uploadErrorMessage(httpError(400, { fieldErrors: [{ field: 'file', message: 'x' }] }))).toBe(
      'アップロードに失敗しました。もう一度お試しください',
    )
  })
})
