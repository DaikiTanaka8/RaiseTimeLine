/** 既定アイコンの色（prototype の defaultAvatar と同じ組み合わせ）. */
export const AVATAR_PALETTE = [
  ['#5b7cfa', '#7f5af0'],
  ['#f2994a', '#eb5757'],
  ['#27ae60', '#2d9cdb'],
  ['#e056a0', '#f2994a'],
  ['#0fb9b1', '#3867d6'],
  ['#8854d0', '#eb3b5a'],
  ['#20bf6b', '#0fb9b1'],
  ['#fa8231', '#f7b731'],
]

/** handle から既定アイコンの色を決める（同じユーザーは常に同じ色）. handle は大文字小文字を区別しない. */
export function avatarColors(handle) {
  let hash = 0
  for (const ch of String(handle ?? '').toLowerCase()) {
    hash = (hash * 31 + ch.codePointAt(0)) >>> 0
  }
  return AVATAR_PALETTE[hash % AVATAR_PALETTE.length]
}

/** 既定アイコンに出す頭文字（表示名の最初の 1 文字. 絵文字も 1 文字. 空なら ?）. */
export const avatarInitial = (displayName) => Array.from(String(displayName ?? '').trim())[0] ?? '?'
