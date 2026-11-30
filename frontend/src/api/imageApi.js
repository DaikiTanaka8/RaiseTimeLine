import { api } from './client.js'
import { statusOf, toFormErrors } from './errors.js'

// 入力ルールは docs/機能定義書/F12-画像アップロード.md（バックエンドの ImageService と同じ）
export const MAX_IMAGE_BYTES = 5 * 1024 * 1024
export const IMAGE_TYPES = ['image/jpeg', 'image/png', 'image/gif', 'image/webp']
/** <input type="file"> の accept 属性. */
export const IMAGE_ACCEPT = IMAGE_TYPES.join(',')

/**
 * 送信前の形式・サイズのチェック. ブラウザが判定した種類で見るだけなので、最終的な判定（中身）はサーバーが行う.
 * @returns {string} エラーメッセージ. 問題なければ空文字
 */
export function checkImageFile(file) {
  if (!IMAGE_TYPES.includes(file.type)) return 'jpeg・png・gif・webp のみ使えます'
  if (file.size > MAX_IMAGE_BYTES) return '画像は5MB以下にしてください'
  return ''
}

/**
 * 画像を 1 枚アップロードする（F12）. 投稿（imageKeys）やプロフィール更新（avatarKey）でキーを指定して紐づける.
 * サーバーは CSRF 対策で X-Requested-With ヘッダーを必須にしている.
 *
 * @param purpose post（投稿画像）/ avatar（アイコン）
 * @returns {Promise<{ imageKey: string, url: string }>}
 */
export const uploadImage = (file, purpose) => {
  const form = new FormData()
  form.append('file', file)
  form.append('purpose', purpose)
  return api
    .post('/images', form, { headers: { 'X-Requested-With': 'XMLHttpRequest' } })
    .then((r) => r.data)
}

/** アップロード失敗の表示用メッセージ. 上限超過で JSON 以外の 413 が返った場合も同じ文言にする. */
export function uploadErrorMessage(error) {
  if (statusOf(error) === 413) return '画像は5MB以下にしてください'
  return toFormErrors(error).message || 'アップロードに失敗しました。もう一度お試しください'
}
