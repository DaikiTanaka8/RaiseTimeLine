import { useEffect, useRef, useState } from 'react'
import { toFormErrors } from '../api/errors.js'
import { checkImageFile, IMAGE_ACCEPT, uploadErrorMessage, uploadImage } from '../api/imageApi.js'
import { createPost } from '../api/postApi.js'
import { useAuth } from '../auth/useAuth.js'
import { countChars } from '../utils/text.js'
import Avatar from './Avatar.jsx'
import { CloseIcon, ImageIcon } from './Icons.jsx'

const MAX_LENGTH = 280
const MAX_IMAGES = 4

let nextAttachmentId = 1

/**
 * 投稿フォーム（F05）. 本文（280 文字以内）と画像（最大 4 枚. F12）.
 *
 * 画像は選んだ時点で 1 枚ずつ POST /images でアップロードし、投稿時にはキーだけを送る.
 * プレビューはアップロードを待たずに手元のファイルから表示する. × で取り消した画像はサーバーに残るが、
 * どこにも使われないので翌日以降の定期処理で削除される.
 *
 * 本文・画像がともに空、本文が 280 文字超、アップロード中のときは投稿ボタンを無効にする.
 */
export default function Composer({ onPosted }) {
  const { user } = useAuth()
  const [body, setBody] = useState('')
  // { id, previewUrl, imageKey（アップロード中は null） }
  const [attachments, setAttachments] = useState([])
  const [posting, setPosting] = useState(false)
  const [error, setError] = useState('')
  const textareaRef = useRef(null)
  const fileInputRef = useRef(null)
  const previewUrlsRef = useRef(new Set())

  // 画面を離れたらプレビュー用の URL を解放する
  useEffect(() => {
    const urls = previewUrlsRef.current
    return () => urls.forEach((url) => URL.revokeObjectURL(url))
  }, [])

  const length = countChars(body)
  const uploading = attachments.some((a) => !a.imageKey)
  const hasContent = length > 0 || attachments.length > 0
  const canSubmit = !posting && !uploading && hasContent && length <= MAX_LENGTH
  const canAttach = !posting && attachments.length < MAX_IMAGES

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

  const releasePreview = (url) => {
    URL.revokeObjectURL(url)
    previewUrlsRef.current.delete(url)
  }

  const removeAttachment = (id) => {
    setAttachments((prev) => {
      const target = prev.find((a) => a.id === id)
      if (target) releasePreview(target.previewUrl)
      return prev.filter((a) => a.id !== id)
    })
  }

  const handleFiles = (e) => {
    const files = Array.from(e.target.files ?? [])
    // 同じファイルをもう一度選べるように空にする
    e.target.value = ''
    setError('')
    const room = MAX_IMAGES - attachments.length
    if (files.length > room) setError(`画像は${MAX_IMAGES}枚までです`)

    for (const file of files.slice(0, Math.max(room, 0))) {
      const message = checkImageFile(file)
      if (message) {
        setError(message)
        continue
      }
      const id = nextAttachmentId++
      const previewUrl = URL.createObjectURL(file)
      previewUrlsRef.current.add(previewUrl)
      setAttachments((prev) => [...prev, { id, previewUrl, imageKey: null }])
      uploadImage(file, 'post').then(
        ({ imageKey }) =>
          setAttachments((prev) => prev.map((a) => (a.id === id ? { ...a, imageKey } : a))),
        (err) => {
          removeAttachment(id)
          setError(uploadErrorMessage(err))
        },
      )
    }
  }

  const handleSubmit = async (e) => {
    e.preventDefault()
    if (!canSubmit) return
    setPosting(true)
    setError('')
    try {
      const post = await createPost({ body, imageKeys: attachments.map((a) => a.imageKey) })
      setBody('')
      attachments.forEach((a) => releasePreview(a.previewUrl))
      setAttachments([])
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
        {attachments.length > 0 && (
          <ul className="previews" aria-label="添付する画像">
            {attachments.map((a, i) => (
              <li key={a.id} className={`preview${a.imageKey ? '' : ' uploading'}`}>
                <img src={a.previewUrl} alt={`添付画像 ${i + 1}`} />
                {!a.imageKey && <span className="preview-status">アップロード中…</span>}
                <button
                  type="button"
                  className="preview-remove"
                  aria-label={`添付画像 ${i + 1} を取り消す`}
                  onClick={() => removeAttachment(a.id)}
                  disabled={posting}
                >
                  <CloseIcon />
                </button>
              </li>
            ))}
          </ul>
        )}
        {error && (
          <p className="field-error" role="alert">
            {error}
          </p>
        )}
        <div className="composer-bar">
          <button
            type="button"
            className="attach-btn"
            onClick={() => fileInputRef.current?.click()}
            disabled={!canAttach}
          >
            <ImageIcon />
            画像を追加 ({attachments.length}/{MAX_IMAGES})
          </button>
          <input
            ref={fileInputRef}
            type="file"
            accept={IMAGE_ACCEPT}
            multiple
            hidden
            onChange={handleFiles}
          />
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
