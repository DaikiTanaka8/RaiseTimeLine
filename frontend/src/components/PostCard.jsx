import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { statusOf } from '../api/errors.js'
import { deletePost, updatePost } from '../api/postApi.js'
import { useAuth } from '../auth/useAuth.js'
import { useToast } from '../toast/useToast.js'
import { formatAbsolute, formatRelative } from '../utils/date.js'
import { isSameHandle, profilePath } from '../utils/user.js'
import Avatar from './Avatar.jsx'
import ConfirmDialog from './ConfirmDialog.jsx'
import { CommentIcon } from './Icons.jsx'
import InlineEditor from './InlineEditor.jsx'
import LikeButton from './LikeButton.jsx'
import OwnerMenu from './OwnerMenu.jsx'
import PostImages from './PostImages.jsx'

const MAX_LENGTH = 280

/**
 * 投稿カード（docs/画面設計.md 3 章）.
 * ※ 閲覧数・インプレッション・リポストボタンは表示しない（差別化ポイント）
 *
 * - mode="list": タイムラインなど. カードを押すと投稿詳細（S04）へ移る
 * - mode="detail": 投稿詳細. 本文を大きく、日時を秒まで表示する（F08）
 *
 * アイコン・表示名を押すと投稿者のプロフィール（S05）へ移る.
 * 自分の投稿にだけ [⋯]（編集／削除. F06）を表示する. 編集できるのは本文のみで、その場で編集する
 * （画像付きの投稿は本文を空にできる）. 画像（F12）は本文の下に表示し、押すと拡大する.
 *
 * @param onChange いいねの結果（{ likeCount, likedByMe }）や編集後の投稿を反映する
 * @param onGone 投稿が削除されていた（404）ときに呼ぶ
 * @param onDeleted 自分で投稿を削除したときに呼ぶ
 */
export default function PostCard({ post, mode = 'list', onChange, onGone, onDeleted }) {
  const navigate = useNavigate()
  const { user } = useAuth()
  const showToast = useToast()
  const [editing, setEditing] = useState(false)
  const [confirming, setConfirming] = useState(false)
  const { author } = post
  const detail = mode === 'detail'
  const mine = isSameHandle(user.handle, author.handle)
  const href = `/posts/${post.id}`
  const authorHref = profilePath(author.handle)

  // カードのどこを押しても詳細へ. ただしリンク・ボタンを押したとき、文字を選択しているとき、編集中は除く.
  // 確認ダイアログは body 直下に出すが React のイベントはカードまで伝わるので、カードの外の要素も除く
  const handleClick = (e) => {
    if (editing || !e.currentTarget.contains(e.target)) return
    if (e.target.closest('a, button')) return
    if (window.getSelection()?.toString()) return
    navigate(href)
  }

  /** 404・403 はここで処理する. それ以外は InlineEditor にエラーを表示させるため投げ直す. */
  const save = async (body) => {
    try {
      onChange(await updatePost(post.id, body))
      setEditing(false)
      showToast('投稿を更新しました')
    } catch (err) {
      const status = statusOf(err)
      if (status === 404) {
        onGone()
        return
      }
      if (status === 403) {
        setEditing(false)
        showToast('この操作は許可されていません', 'error')
        return
      }
      throw err
    }
  }

  const remove = async () => {
    setConfirming(false)
    try {
      await deletePost(post.id)
      showToast('投稿を削除しました')
      onDeleted()
    } catch (err) {
      const status = statusOf(err)
      if (status === 404) {
        onGone()
      } else if (status === 403) {
        showToast('この操作は許可されていません', 'error')
      } else if (status !== 401) {
        // 401 はログイン切れとして S01 へ移るので、ここでは何もしない
        showToast('投稿を削除できませんでした', 'error')
      }
    }
  }

  return (
    <article
      className={`post-card ${detail ? 'detail' : editing ? '' : 'clickable'}`}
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
          {mine && !editing && (
            <OwnerMenu onEdit={() => setEditing(true)} onDelete={() => setConfirming(true)} />
          )}
        </header>
        {editing ? (
          <InlineEditor
            initial={post.body}
            max={MAX_LENGTH}
            allowEmpty={post.images.length > 0}
            onSave={save}
            onCancel={() => setEditing(false)}
          />
        ) : (
          // 本文は React がエスケープするのでそのまま表示する（改行は CSS で保持）
          post.body && <div className="post-body">{post.body}</div>
        )}
        <PostImages images={post.images} />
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
      {confirming && (
        <ConfirmDialog
          message="この投稿を削除しますか？画像・コメント・いいねも削除されます"
          okLabel="削除する"
          onOk={remove}
          onCancel={() => setConfirming(false)}
        />
      )}
    </article>
  )
}
