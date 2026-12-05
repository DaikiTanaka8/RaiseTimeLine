import { cleanText, countChars } from './text.js'

// 入力ルールは docs/機能定義書/F01-ユーザー登録.md・F04-プロフィール編集.md（バックエンドの SignupRequest・UserService と同じ）
const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
const PASSWORD = /^(?=.*[A-Za-z])(?=.*[0-9])[\x21-\x7E]{8,72}$/
const HANDLE = /^[A-Za-z0-9_]{3,15}$/

export const MAX_EMAIL = 254
export const MAX_DISPLAY_NAME = 30
export const MAX_BIO = 160

/**
 * 新規登録（S02）の送信前の形式チェック. 最終的な検証・重複チェックはサーバーが行う.
 * @returns {Record<string, string>} 項目ごとのエラー. 問題なければ空のオブジェクト
 */
export function validateSignup(values) {
  const fields = {}
  const email = values.email.trim()
  if (!email) fields.email = 'メールアドレスを入力してください'
  else if (!EMAIL.test(email) || email.length > MAX_EMAIL)
    fields.email = 'メールアドレスの形式が正しくありません'

  if (!values.password) fields.password = 'パスワードを入力してください'
  else if (!PASSWORD.test(values.password))
    fields.password =
      'パスワードは8〜72文字の半角英数記号で、英字と数字をそれぞれ1文字以上含めてください'

  if (!values.handle) fields.handle = 'IDを入力してください'
  else if (!HANDLE.test(values.handle)) fields.handle = 'IDは3〜15文字の半角英数字と_で入力してください'

  const displayName = values.displayName.trim()
  if (!displayName) fields.displayName = '表示名を入力してください'
  // 絵文字も 1 文字として数える（サーバー・プロフィール編集と同じ）
  else if (countChars(displayName) > MAX_DISPLAY_NAME)
    fields.displayName = `表示名は${MAX_DISPLAY_NAME}文字以内で入力してください`

  return fields
}

/**
 * プロフィール編集（S06）の送信前の形式チェック. 最終的な検証はサーバーが行う.
 * @returns {Record<string, string>} 項目ごとのエラー. 問題なければ空のオブジェクト
 */
export function validateProfile(values) {
  const fields = {}
  const displayName = cleanText(values.displayName)
  if (!displayName) fields.displayName = '表示名を入力してください'
  else if (countChars(displayName) > MAX_DISPLAY_NAME)
    fields.displayName = `表示名は${MAX_DISPLAY_NAME}文字以内で入力してください`
  if (countChars(values.bio) > MAX_BIO) fields.bio = `自己紹介は${MAX_BIO}文字以内で入力してください`
  return fields
}
