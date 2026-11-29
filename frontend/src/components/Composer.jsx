import { useRef, useState } from 'react'
import { toFormErrors } from '../api/errors.js'
import { createPost } from '../api/postApi.js'
import { useAuth } from '../auth/useAuth.js'
import { countChars } from '../utils/text.js'
import Avatar from './Avatar.jsx'

const MAX_LENGTH = 280

/**
 * 投稿フォーム（F05）. 本文のみ（画像の添付は F12 で追加する）.
 * 本文が空または 280 文字超のときは投稿ボタンを無効にする.
 */
export default function Composer({ onPosted }) {
  const { user } = useAuth()
  const [body, setBody] = useState('')
  const [posting, setPosting] = useState(false)
  const [error, setError] = useState('')
  const textareaRef = useRef(null)

  const length = countChars(body)
  const canSubmit = !posting && length > 0 && length <= MAX_LENGTH

  /** 入力に合わせて高さを広げる. */
  const autoGrow = () => {
    const ta = textareaRef.current
    if (!ta) return
    ta.style.height = 'auto'
    ta.style.height = `${ta.scrollHeight}px`
  }

  const handleChange = (e) => {
    setBody(e.target.value)
    setError('')
    autoGrow()
  }

  const handleSubmit = async (e) => {
    e.preventDefault()
    if (!canSubmit) return
    setPosting(true)
    setError('')
    try {
      const post = await createPost({ body })
      setBody('')
      // 値を空にした後の高さに戻す
      requestAnimationFrame(autoGrow)
      onPosted(post)
    } catch (err) {
      const { fields, message } = toFormErrors(err)
      setError(fields.body ?? fields.imageKeys ?? message)
    } finally {
      setPosting(false)
    }
  }

  // Ctrl / ⌘ + Enter で投稿
  const handleKeyDown = (e) => {
    if (e.key === 'Enter' && (e.metaKey || e.ctrlKey)) handleSubmit(e)
  }

  return (
    <section className="composer">
      <Avatar user={user} />
      <form className="composer-main" onSubmit={handleSubmit} noValidate>
        <textarea
          ref={textareaRef}
          name="body"
          rows={2}
          placeholder="いまどうしてる？"
          aria-label="投稿本文"
          aria-invalid={error ? 'true' : undefined}
          value={body}
          onChange={handleChange}
          onKeyDown={handleKeyDown}
        />
        {error && (
          <p className="field-error" role="alert">
            {error}
          </p>
        )}
        <div className="composer-bar">
          <span className="bar-right">
            <span className={`counter${length > MAX_LENGTH ? ' over' : ''}`}>
              {length}/{MAX_LENGTH}
            </span>
            <button type="submit" className="btn btn-primary" disabled={!canSubmit}>
              {posting ? '投稿中…' : '投稿する'}
            </button>
          </span>
        </div>
      </form>
    </section>
  )
}
