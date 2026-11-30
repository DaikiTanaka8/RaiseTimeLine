import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { toFormErrors } from '../api/errors.js'
import { countChars } from '../utils/text.js'

/**
 * その場で本文を編集する欄（prototype の openInlineEditor）.
 * 空（allowEmpty のときを除く）・上限超のときは保存ボタンを無効にする. Ctrl / ⌘ + Enter で保存、Esc でキャンセル.
 *
 * onSave(body) が失敗（reject）したら、エラーをこの欄に表示して編集を続けられるようにする.
 * 成功したときに欄を閉じるのは呼び出し側.
 */
export default function InlineEditor({ initial, max, allowEmpty = false, onSave, onCancel }) {
  const [value, setValue] = useState(initial)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const textareaRef = useRef(null)

  const length = countChars(value)
  const canSave = !saving && (allowEmpty || length > 0) && length <= max

  // 入力に合わせて高さを広げる
  useLayoutEffect(() => {
    const ta = textareaRef.current
    ta.style.height = 'auto'
    ta.style.height = `${ta.scrollHeight}px`
  }, [value])

  // 開いたらカーソルを末尾に置く
  useEffect(() => {
    const ta = textareaRef.current
    ta.focus()
    ta.setSelectionRange(ta.value.length, ta.value.length)
  }, [])

  const save = async () => {
    if (!canSave) return
    setSaving(true)
    setError('')
    try {
      await onSave(value)
    } catch (err) {
      const { fields, message } = toFormErrors(err)
      setError(fields.body ?? message)
    } finally {
      setSaving(false)
    }
  }

  const handleKeyDown = (e) => {
    if (e.key === 'Enter' && (e.metaKey || e.ctrlKey)) {
      e.preventDefault()
      save()
    } else if (e.key === 'Escape') {
      onCancel()
    }
  }

  return (
    <div className="inline-editor">
      <textarea
        ref={textareaRef}
        rows={3}
        aria-label="本文を編集"
        aria-invalid={error ? 'true' : undefined}
        value={value}
        onChange={(e) => {
          setValue(e.target.value)
          setError('')
        }}
        onKeyDown={handleKeyDown}
      />
      {error && (
        <p className="field-error" role="alert">
          {error}
        </p>
      )}
      <div className="editor-bar">
        <span className="bar-right">
          <span className={`counter${length > max ? ' over' : ''}`}>
            {length}/{max}
          </span>
          <button type="button" className="btn btn-ghost" onClick={onCancel} disabled={saving}>
            キャンセル
          </button>
          <button type="button" className="btn btn-primary" onClick={save} disabled={!canSave}>
            {saving ? '保存中…' : '保存'}
          </button>
        </span>
      </div>
    </div>
  )
}
