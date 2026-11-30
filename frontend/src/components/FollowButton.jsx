import { useRef } from 'react'
import { statusOf } from '../api/errors.js'
import { followUser, unfollowUser } from '../api/userApi.js'
import { useAuth } from '../auth/useAuth.js'
import { useToast } from '../toast/useToast.js'
import { isSameHandle } from '../utils/user.js'

/**
 * フォロー／フォロー中ボタン（F13）. 自分自身には出さない.
 * 「フォロー中」にマウスを乗せると「フォロー解除」に変わり、1 クリックで解除する.
 *
 * 楽観的更新: 押した瞬間に onChange で画面を更新し、応答のフォロワー数（他の人のフォローも含む）で上書きする.
 * 失敗したら元に戻す. 応答待ちの間に押されても無視する（連打対策. API も冪等）.
 *
 * @param user followedByMe・followerCount を持つユーザー
 * @param onChange ({ followedByMe, followerCount }) を受け取り、ユーザーに反映する
 */
export default function FollowButton({ user, onChange }) {
  const { user: me } = useAuth()
  const showToast = useToast()
  const inFlight = useRef(false)

  if (isSameHandle(me.handle, user.handle)) return null

  const { followedByMe: following, followerCount: count } = user

  const toggle = async () => {
    if (inFlight.current) return
    inFlight.current = true
    onChange({ followedByMe: !following, followerCount: Math.max(0, count + (following ? -1 : 1)) })
    try {
      onChange(following ? await unfollowUser(user.handle) : await followUser(user.handle))
    } catch (err) {
      onChange({ followedByMe: following, followerCount: count })
      const status = statusOf(err)
      if (status === 404) {
        showToast('ユーザーが見つかりません', 'error')
      } else if (status !== 401) {
        // 401 はログイン切れとして S01 へ移るので、ここでは何もしない
        showToast('操作に失敗しました', 'error')
      }
    } finally {
      inFlight.current = false
    }
  }

  if (following) {
    return (
      <button
        type="button"
        className="btn btn-outline follow-btn following"
        aria-pressed="true"
        aria-label={`${user.displayName}をフォロー中（押すとフォロー解除）`}
        onClick={toggle}
      >
        <span className="t-default">フォロー中</span>
        <span className="t-hover">フォロー解除</span>
      </button>
    )
  }
  return (
    <button
      type="button"
      className="btn btn-dark follow-btn"
      aria-pressed="false"
      aria-label={`${user.displayName}をフォロー`}
      onClick={toggle}
    >
      フォロー
    </button>
  )
}
