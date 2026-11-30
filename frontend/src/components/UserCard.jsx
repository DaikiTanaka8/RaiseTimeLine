import { Link, useNavigate } from 'react-router'
import { truncate } from '../utils/text.js'
import { profilePath } from '../utils/user.js'
import Avatar from './Avatar.jsx'
import FollowButton from './FollowButton.jsx'

/** 自己紹介の抜粋の最大文字数. */
const BIO_EXCERPT = 70

/**
 * ユーザーカード（フォロー・フォロワー一覧 S07. 検索 S08 でも使う）.
 * アイコン・表示名・@handle・自己紹介の抜粋・フォローボタン. カードを押すとプロフィール（S05）へ.
 *
 * @param onChange フォロー操作の結果（{ followedByMe, followerCount }）をユーザーに反映する
 */
export default function UserCard({ user, onChange }) {
  const navigate = useNavigate()
  const href = profilePath(user.handle)

  // カードのどこを押してもプロフィールへ. ただしリンク・ボタンを押したときと、文字を選択しているときは除く
  const handleClick = (e) => {
    if (e.target.closest('a, button')) return
    if (window.getSelection()?.toString()) return
    navigate(href)
  }

  return (
    <article className="user-card" onClick={handleClick}>
      <Link to={href} tabIndex={-1} aria-hidden="true">
        <Avatar user={user} />
      </Link>
      <div className="user-card-main">
        <div className="user-card-head">
          <div>
            <Link className="name" to={href}>
              {user.displayName}
            </Link>
            <div className="handle">@{user.handle}</div>
          </div>
          <FollowButton user={user} onChange={onChange} />
        </div>
        {user.bio && <p className="bio-excerpt">{truncate(user.bio, BIO_EXCERPT)}</p>}
      </div>
    </article>
  )
}
