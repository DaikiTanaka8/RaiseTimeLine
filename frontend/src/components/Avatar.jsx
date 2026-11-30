/** 既定アイコンの色（prototype の defaultAvatar と同じ組み合わせ）. */
const PALETTE = [
  ['#5b7cfa', '#7f5af0'],
  ['#f2994a', '#eb5757'],
  ['#27ae60', '#2d9cdb'],
  ['#e056a0', '#f2994a'],
  ['#0fb9b1', '#3867d6'],
  ['#8854d0', '#eb3b5a'],
  ['#20bf6b', '#0fb9b1'],
  ['#fa8231', '#f7b731'],
]

/** handle から色を決める（同じユーザーは常に同じ色）. handle は大文字小文字を区別しない. */
function colorsOf(handle) {
  let hash = 0
  for (const ch of String(handle ?? '').toLowerCase()) {
    hash = (hash * 31 + ch.codePointAt(0)) >>> 0
  }
  return PALETTE[hash % PALETTE.length]
}

/**
 * ユーザーのアイコン. 画像が未設定（avatarUrl が null）なら表示名の頭文字を表示する.
 * アイコン画像の表示は画像（F12）で対応する.
 *
 * @param size sm（36px）/ md（44px. 既定）/ xl（112px. プロフィール）
 */
export default function Avatar({ user, size = 'md' }) {
  const className = `avatar${size === 'md' ? '' : ` ${size}`}`
  const alt = `${user.displayName}のアイコン`
  if (user.avatarUrl) {
    return <img className={className} src={user.avatarUrl} alt={alt} />
  }
  const [c1, c2] = colorsOf(user.handle)
  const initial = Array.from(String(user.displayName ?? '').trim())[0] ?? '?'
  return (
    <span
      className={`${className} avatar-default`}
      style={{ background: `linear-gradient(135deg, ${c1}, ${c2})` }}
      role="img"
      aria-label={alt}
    >
      {initial}
    </span>
  )
}
