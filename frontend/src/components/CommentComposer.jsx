import { useLayoutEffect, useRef, useState } from 'react'
import { createComment } from '../api/commentApi.js'
import { statusOf, toFormErrors } from '../api/errors.js'
import { useAuth } from '../auth/useAuth.js'
import { countChars } from '../utils/text.js'
import Avatar from './Avatar.jsx'

const MAX_LENGTH = 140

/**
 * コメント入力欄（F09）. 投稿者以外の第三者も書ける.
 * 本文が空または 140 文字超のときは送信ボタンを無効にする. Ctrl / ⌘ + Enter で送信.
 *
 * @param onCreated 作成したコメントを受け取る
 * @param onPostGone 投稿が削除されていた（404）ときに呼ぶ
 */
export default function CommentComposer({ postId, onCreated, onPostGone }) {
  const { user } = useAuth()
  const [body, setBody] = useState('')
  const [sending, setSending] = useState(false)
  const [error, setError] = useState('')
  const textareaRef = useRef(null)

  const length = countChars(body)
  const canSubmit = !sending && length > 0 && length <= MAX_LENGTH

  // 入力に合わせて高さを広げる（送信後に空にしたときは元に戻る）
  useLayoutEffect(() => {
    const ta = textareaRef.current
    ta.style.height = 'auto'
    ta.style.height = `${ta.scrollHeight}px`
  }, [body])

  const handleSubmit = async (e) => {
    e.preventDefault()
    if (!canSubmit) return
    setSending(true)
    setError('')
    try {
      const comment = await createComment(postId, body)
      setBody('')
      onCreated(comment)
    } catch (err) {
      const status = statusOf(err)
      if (status === 404) {
        onPostGone()
      } else if (status !== 401) {
        const { fields, message } = toFormErrors(err)
        setError(fields.body ?? message)
      }
    } finally {
      setSending(false)
    }
  }

  const handleKeyDown = (e) => {
    if (e.key === 'Enter' && (e.metaKey || e.ctrlKey)) handleSubmit(e)
  }

  return (
    <form className="comment-composer" onSubmit={handleSubmit} noValidate>
      <Avatar user={user} size="sm" />
      <div className="cc-main">
        <textarea
          ref={textareaRef}
          name="body"
          rows={1}
          placeholder="コメントを入力"
          aria-label="コメント"
          aria-invalid={error ? 'true' : undefined}
          value={body}
          onChange={(e) => {
            setBody(e.target.value)
            setError('')
          }}
          onKeyDown={handleKeyDown}
        />
        {error && (
          <p className="field-error" role="alert">
            {error}
          </p>
        )}
        <div className="cc-bar">
          <span className="bar-right">
            <span className={`counter${length > MAX_LENGTH ? ' over' : ''}`}>
              {length}/{MAX_LENGTH}
            </span>
            <button type="submit" className="btn btn-primary" disabled={!canSubmit}>
              {sending ? '送信中…' : 'コメントする'}
            </button>
          </span>
        </div>
      </div>
    </form>
  )
}
