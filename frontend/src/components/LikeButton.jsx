import { useRef, useState } from 'react'
import { statusOf } from '../api/errors.js'
import { likePost, unlikePost } from '../api/postApi.js'
import { useToast } from '../toast/useToast.js'
import { HeartFillIcon, HeartIcon } from './Icons.jsx'

/**
 * いいねボタン（F11）. 件数は 0 でも表示する.
 *
 * 楽観的更新: 押した瞬間に onChange で画面を更新し、応答の件数（他の人のいいねも含む）で上書きする.
 * 失敗したら元に戻す. 応答待ちの間に押されても無視する（連打対策. API も冪等）.
 *
 * @param onChange ({ likeCount, likedByMe }) を受け取り、投稿に反映する
 * @param onGone 投稿が削除されていた（404）ときに呼ぶ
 */
export default function LikeButton({ post, onChange, onGone }) {
  const showToast = useToast()
  const inFlight = useRef(false)
  const [pop, setPop] = useState(false)
  const { likedByMe: liked, likeCount: count } = post

  const toggle = async () => {
    if (inFlight.current) return
    inFlight.current = true
    onChange({ likedByMe: !liked, likeCount: count + (liked ? -1 : 1) })
    if (!liked) setPop(true)
    try {
      const result = liked ? await unlikePost(post.id) : await likePost(post.id)
      onChange(result)
    } catch (err) {
      onChange({ likedByMe: liked, likeCount: count })
      const status = statusOf(err)
      if (status === 404) {
        onGone()
      } else if (status !== 401) {
        // 401 はログイン切れとして S01 へ移るので、ここでは何もしない
        showToast('いいねできませんでした', 'error')
      }
    } finally {
      inFlight.current = false
    }
  }

  return (
    <button
      type="button"
      className={`action like${liked ? ' liked' : ''}${pop ? ' pop' : ''}`}
      aria-pressed={liked}
      aria-label={`いいね ${count}件`}
      title={liked ? 'いいねを取り消す' : 'いいね'}
      onClick={toggle}
      onAnimationEnd={() => setPop(false)}
    >
      <span className="heart">{liked ? <HeartFillIcon /> : <HeartIcon />}</span>
      <span className="count">{count}</span>
    </button>
  )
}
