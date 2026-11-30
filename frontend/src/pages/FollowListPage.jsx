import { useCallback } from 'react'
import { NavLink, useParams } from 'react-router'
import { fetchFollowers, fetchFollowing } from '../api/userApi.js'
import ListStatus from '../components/ListStatus.jsx'
import LoadError from '../components/LoadError.jsx'
import PageHead from '../components/PageHead.jsx'
import UserCard from '../components/UserCard.jsx'
import { useCursorList } from '../hooks/useCursorList.js'
import { useUser } from '../hooks/useUser.js'
import { profilePath } from '../utils/user.js'
import NotFoundPage from './NotFoundPage.jsx'

const TABS = [
  { key: 'following', label: 'フォロー中', empty: 'まだ誰もフォローしていません' },
  { key: 'followers', label: 'フォロワー', empty: 'まだフォロワーがいません' },
]

/** URL の handle・タブが変わったら作り直す. */
export default function FollowListRoute({ tab }) {
  const { handle } = useParams()
  return <FollowListPage key={`${handle.toLowerCase()}:${tab}`} handle={handle} tab={tab} />
}

/**
 * S07 フォロー・フォロワー一覧（F14）. URL（/following・/followers）で初期タブを決める.
 * 各ユーザーのフォローボタン（F13）は、ログイン中の自分から見たフォロー状態.
 */
function FollowListPage({ handle, tab }) {
  const { status, user, retry } = useUser(handle)

  if (status === 'notFound') return <NotFoundPage embedded />

  const base = profilePath(user?.handle ?? handle)
  return (
    <>
      <PageHead
        title={user?.displayName ?? ''}
        sub={user ? `@${user.handle}` : undefined}
        fallback={base}
      />
      {status === 'loading' && <div className="spinner" role="status" aria-label="読み込み中" />}
      {status === 'error' && <LoadError onRetry={retry} />}
      {status === 'ready' && (
        <>
          <nav className="tabs" role="tablist" aria-label="フォロー・フォロワー">
            {TABS.map((t) => (
              // タブの切り替えで履歴を増やさない（戻るでプロフィールへ戻れるように）
              <NavLink
                key={t.key}
                to={`${base}/${t.key}`}
                replace
                role="tab"
                aria-selected={t.key === tab}
                className={`tab${t.key === tab ? ' active' : ''}`}
              >
                {t.label}
              </NavLink>
            ))}
          </nav>
          <FollowList
            handle={user.handle}
            tab={tab}
            emptyMessage={TABS.find((t) => t.key === tab).empty}
          />
        </>
      )}
    </>
  )
}

/** フォロー中またはフォロワーのユーザーカード一覧（フォロー日時の新しい順. 無限スクロール）. */
function FollowList({ handle, tab, emptyMessage }) {
  const fetchPage = useCallback(
    (cursor, signal) =>
      (tab === 'following' ? fetchFollowing : fetchFollowers)(handle, cursor, signal),
    [handle, tab],
  )
  // ユーザーオブジェクトに id はないので handle で重複を除く
  const { items, setItems, status, loadMore, retry } = useCursorList(fetchPage, {
    keyOf: (u) => u.handle,
  })

  const updateUser = (userHandle, patch) =>
    setItems((prev) => prev.map((u) => (u.handle === userHandle ? { ...u, ...patch } : u)))

  return (
    <div>
      {items.map((u) => (
        <UserCard key={u.handle} user={u} onChange={(patch) => updateUser(u.handle, patch)} />
      ))}
      <ListStatus
        status={status}
        itemCount={items.length}
        onLoadMore={loadMore}
        onRetry={retry}
        emptyMessage={emptyMessage}
      />
    </div>
  )
}
