import { avatarColors, avatarInitial } from '../utils/avatar.js'

/**
 * ユーザーのアイコン. 画像（avatarUrl. 署名付き URL）は正方形に切り抜いて表示し、未設定（null）なら表示名の頭文字を表示する.
 *
 * @param size sm（36px）/ md（44px. 既定）/ xl（112px. プロフィール）
 */
export default function Avatar({ user, size = 'md' }) {
  const className = `avatar${size === 'md' ? '' : ` ${size}`}`
  const alt = `${user.displayName}のアイコン`
  if (user.avatarUrl) {
    return <img className={className} src={user.avatarUrl} alt={alt} />
  }
  const [c1, c2] = avatarColors(user.handle)
  const initial = avatarInitial(user.displayName)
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
