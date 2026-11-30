/** 改行コードを \n にそろえ、前後の空白を除く（R01。サーバーと同じ正規化）. */
export const cleanText = (s) => String(s ?? '').replace(/\r\n?/g, '\n').trim()

/** 文字数. 絵文字などのサロゲートペアも 1 文字として数える（サーバーのコードポイント数と一致）. */
export const countChars = (s) => Array.from(cleanText(s)).length

/** n 文字を超えたら切り詰めて「…」を付ける（自己紹介の抜粋など）. 絵文字も 1 文字として数える. */
export function truncate(s, n) {
  const chars = Array.from(String(s ?? ''))
  return chars.length > n ? `${chars.slice(0, n).join('')}…` : chars.join('')
}
