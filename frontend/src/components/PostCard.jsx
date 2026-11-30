import { Link, useNavigate } from 'react-router'
import { formatAbsolute, formatRelative } from '../utils/date.js'
import { profilePath } from '../utils/user.js'
import Avatar from './Avatar.jsx'
import { CommentIcon } from './Icons.jsx'
import LikeButton from './LikeButton.jsx'

/**
 * 投稿カード（docs/画面設計.md 3 章）.
 * ※ 閲覧数・インプレッション・リポストボタンは表示しない（差別化ポイント）
 *
 * - mode="list": タイムラインなど. カードを押すと投稿詳細（S04）へ移る
 * - mode="detail": 投稿詳細. 本文を大きく、日時を秒まで表示する（F08）
 *
 * アイコン・表示名を押すと投稿者のプロフィール（S05）へ移る.
 * 編集削除（F06）・画像（F12）は各機能の実装時に追加する.
 *
 * @param onChange いいねの結果（{ likeCount, likedByMe }）を投稿に反映する
 * @param onGone 投稿が削除されていたときに呼ぶ
 */
export default function PostCard({ post, mode = 'list', onChange, onGone }) {
  const navigate = useNavigate()
  const { author } = post
  const detail = mode === 'detail'
  const href = `/posts/${post.id}`
  const authorHref = profilePath(author.handle)

  // カードのどこを押しても詳細へ. ただしリンク・ボタンを押したときと、文字を選択しているときは除く
  const handleClick = (e) => {
    if (e.target.closest('a, button')) return
    if (window.getSelection()?.toString()) return
    navigate(href)
  }

  return (
    <article
      className={`post-card ${detail ? 'detail' : 'clickable'}`}
      onClick={detail ? undefined : handleClick}
    >
      <Link className="post-avatar" to={authorHref} tabIndex={-1} aria-hidden="true">
        <Avatar user={author} />
      </Link>
      <div className="post-main">
        <header className="post-head">
          <Link className="name" to={authorHref}>
            {author.displayName}
          </Link>
          <span className="handle">@{author.handle}</span>
          {!detail && (
            <>
              <span className="sep" aria-hidden="true">
                ・
              </span>
              <Link className="time-link" to={href}>
                <time dateTime={post.createdAt} title={formatAbsolute(post.createdAt)}>
                  {formatRelative(post.createdAt)}
                </time>
              </Link>
              {post.edited && <span className="edited">・編集済み</span>}
            </>
          )}
        </header>
        {/* 本文は React がエスケープするのでそのまま表示する（改行は CSS で保持） */}
        {post.body && <div className="post-body">{post.body}</div>}
        {detail && (
          <div className="post-meta">
            <time dateTime={post.createdAt}>{formatAbsolute(post.createdAt, true)}</time>
            {post.edited && <span className="edited">・編集済み</span>}
          </div>
        )}
        <footer className="post-actions">
          {detail ? (
            <span className="action comment" aria-label={`コメント ${post.commentCount}件`}>
              <CommentIcon />
              <span className="count">{post.commentCount}</span>
            </span>
          ) : (
            <Link className="action comment" to={href} title="コメント" aria-label={`コメント ${post.commentCount}件`}>
              <CommentIcon />
              <span className="count">{post.commentCount}</span>
            </Link>
          )}
          <LikeButton post={post} onChange={onChange} onGone={onGone} />
        </footer>
      </div>
    </article>
  )
}
