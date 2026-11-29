import { formatAbsolute, formatRelative } from '../utils/date.js'
import Avatar from './Avatar.jsx'
import { CommentIcon, HeartIcon } from './Icons.jsx'

/**
 * 投稿カード（docs/画面設計.md 3 章）.
 * ※ 閲覧数・インプレッション・リポストボタンは表示しない（差別化ポイント）
 *
 * 投稿詳細（F08）・いいね（F11）・編集削除（F06）・画像（F12）は各機能の実装時に追加する。
 * いまはコメント数・いいね数の表示のみ.
 */
export default function PostCard({ post }) {
  const { author } = post
  return (
    <article className="post-card">
      <div className="post-avatar">
        <Avatar user={author} />
      </div>
      <div className="post-main">
        <header className="post-head">
          <span className="name">{author.displayName}</span>
          <span className="handle">@{author.handle}</span>
          <span className="sep" aria-hidden="true">
            ・
          </span>
          <time dateTime={post.createdAt} title={formatAbsolute(post.createdAt)}>
            {formatRelative(post.createdAt)}
          </time>
          {post.edited && <span className="edited">・編集済み</span>}
        </header>
        {/* 本文は React がエスケープするのでそのまま表示する（改行は CSS で保持） */}
        {post.body && <div className="post-body">{post.body}</div>}
        <footer className="post-actions">
          <span className="action" aria-label={`コメント ${post.commentCount}件`}>
            <CommentIcon />
            <span className="count">{post.commentCount}</span>
          </span>
          <span className="action" aria-label={`いいね ${post.likeCount}件`}>
            <HeartIcon />
            <span className="count">{post.likeCount}</span>
          </span>
        </footer>
      </div>
    </article>
  )
}
