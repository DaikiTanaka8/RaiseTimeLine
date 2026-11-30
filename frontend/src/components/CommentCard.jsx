import { useState } from 'react'
import { Link } from 'react-router'
import { deleteComment, updateComment } from '../api/commentApi.js'
import { statusOf } from '../api/errors.js'
import { useAuth } from '../auth/useAuth.js'
import { useToast } from '../toast/useToast.js'
import { formatAbsolute, formatRelative } from '../utils/date.js'
import { isSameHandle, profilePath } from '../utils/user.js'
import Avatar from './Avatar.jsx'
import ConfirmDialog from './ConfirmDialog.jsx'
import InlineEditor from './InlineEditor.jsx'
import OwnerMenu from './OwnerMenu.jsx'

const MAX_LENGTH = 140

/**
 * コメントカード（docs/画面設計.md 3 章）. コメントへのいいね・返信ボタンはない（R05）.
 * 自分のコメントにだけ [⋯]（編集／削除. F10）を表示する.
 *
 * @param onUpdated 編集後のコメントを受け取る
 * @param onRemoved 削除した（またはすでに削除されていた）コメントの id を受け取る
 */
export default function CommentCard({ comment, onUpdated, onRemoved }) {
  const { user } = useAuth()
  const showToast = useToast()
  const [editing, setEditing] = useState(false)
  const [confirming, setConfirming] = useState(false)
  const { author } = comment
  const mine = isSameHandle(user.handle, author.handle)
  const authorHref = profilePath(author.handle)

  /** 404・403 はここで処理する. それ以外は InlineEditor にエラーを表示させるため投げ直す. */
  const save = async (body) => {
    try {
      onUpdated(await updateComment(comment.id, body))
      setEditing(false)
      showToast('コメントを更新しました')
    } catch (err) {
      const status = statusOf(err)
      if (status === 404) {
        onRemoved(comment.id)
        showToast('コメントは削除されています', 'error')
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
      await deleteComment(comment.id)
      onRemoved(comment.id)
      showToast('コメントを削除しました')
    } catch (err) {
      const status = statusOf(err)
      if (status === 404) {
        onRemoved(comment.id)
        showToast('コメントは削除されています', 'error')
      } else if (status === 403) {
        showToast('この操作は許可されていません', 'error')
      } else if (status !== 401) {
        showToast('コメントを削除できませんでした', 'error')
      }
    }
  }

  return (
    <article className="comment-card">
      <Link className="post-avatar" to={authorHref} tabIndex={-1} aria-hidden="true">
        <Avatar user={author} size="sm" />
      </Link>
      <div className="post-main">
        <header className="post-head">
          <Link className="name" to={authorHref}>
            {author.displayName}
          </Link>
          <span className="handle">@{author.handle}</span>
          <span className="sep" aria-hidden="true">
            ・
          </span>
          <time dateTime={comment.createdAt} title={formatAbsolute(comment.createdAt)}>
            {formatRelative(comment.createdAt)}
          </time>
          {comment.edited && <span className="edited">・編集済み</span>}
          {mine && !editing && (
            <OwnerMenu onEdit={() => setEditing(true)} onDelete={() => setConfirming(true)} />
          )}
        </header>
        {editing ? (
          <InlineEditor
            initial={comment.body}
            max={MAX_LENGTH}
            onSave={save}
            onCancel={() => setEditing(false)}
          />
        ) : (
          <div className="post-body">{comment.body}</div>
        )}
      </div>
      {confirming && (
        <ConfirmDialog
          message="このコメントを削除しますか？"
          okLabel="削除する"
          onOk={remove}
          onCancel={() => setConfirming(false)}
        />
      )}
    </article>
  )
}
