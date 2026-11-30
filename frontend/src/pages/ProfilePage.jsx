import { Link, useParams } from 'react-router'
import { useAuth } from '../auth/useAuth.js'
import Avatar from '../components/Avatar.jsx'
import FollowButton from '../components/FollowButton.jsx'
import { CalendarIcon } from '../components/Icons.jsx'
import LoadError from '../components/LoadError.jsx'
import PageHead from '../components/PageHead.jsx'
import UserPostList from '../components/UserPostList.jsx'
import { useUser } from '../hooks/useUser.js'
import { formatDate } from '../utils/date.js'
import { isSameHandle, profilePath } from '../utils/user.js'
import NotFoundPage from './NotFoundPage.jsx'

/** URL の handle が変わったら作り直す（状態を確実に初期化するため）. handle は大文字小文字を区別しない. */
export default function ProfileRoute() {
  const { handle } = useParams()
  return <ProfilePage key={handle.toLowerCase()} handle={handle} />
}

/**
 * S05 プロフィール（F03・F13）. ユーザー情報・フォロー数・フォロワー数と、そのユーザーの投稿一覧.
 * 自分なら「プロフィールを編集」、他人ならフォローボタンを出す. 閲覧数は表示しない.
 */
function ProfilePage({ handle }) {
  const { user: me } = useAuth()
  const { status, user, setUser, retry } = useUser(handle)

  if (status === 'notFound') return <NotFoundPage embedded />

  if (status !== 'ready') {
    return (
      <>
        <PageHead title="プロフィール" />
        {status === 'loading' && <div className="spinner" role="status" aria-label="読み込み中" />}
        {status === 'error' && <LoadError onRetry={retry} />}
      </>
    )
  }

  const isMe = isSameHandle(me.handle, user.handle)
  const base = profilePath(user.handle)

  return (
    <>
      <PageHead title={user.displayName} sub={`@${user.handle}`} />
      <section className="profile">
        <div className="profile-cover" />
        <div className="profile-top">
          <Avatar user={user} size="xl" />
          <div className="profile-actions">
            {isMe ? (
              <Link className="btn btn-outline" to="/settings/profile">
                プロフィールを編集
              </Link>
            ) : (
              <FollowButton user={user} onChange={(patch) => setUser((u) => ({ ...u, ...patch }))} />
            )}
          </div>
        </div>
        <h2 className="profile-name">{user.displayName}</h2>
        <div className="handle">@{user.handle}</div>
        {user.bio && <p className="profile-bio">{user.bio}</p>}
        <div className="profile-meta">
          <CalendarIcon />
          <span>{formatDate(user.createdAt)}に登録</span>
        </div>
        <div className="profile-counts">
          <Link to={`${base}/following`}>
            <b>{user.followingCount}</b> フォロー中
          </Link>
          <Link to={`${base}/followers`}>
            <b>{user.followerCount}</b> フォロワー
          </Link>
        </div>
      </section>
      <h2 className="section-title">投稿</h2>
      <UserPostList handle={user.handle} />
    </>
  )
}
