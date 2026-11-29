/** 改行コードを \n にそろえ、前後の空白を除く（R01。サーバーと同じ正規化）. */
export const cleanText = (s) => String(s ?? '').replace(/\r\n?/g, '\n').trim()

/** 文字数. 絵文字などのサロゲートペアも 1 文字として数える（サーバーのコードポイント数と一致）. */
export const countChars = (s) => Array.from(cleanText(s)).length
