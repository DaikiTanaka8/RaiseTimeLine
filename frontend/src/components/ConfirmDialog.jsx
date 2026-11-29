import { useEffect, useId, useRef } from 'react'
import { createPortal } from 'react-dom'

/**
 * 確認ダイアログ（prototype の confirmDialog. window.confirm の代わり）.
 * Esc・背景のクリック・キャンセルで onCancel、OK で onOk. 開いたときは OK ボタンにフォーカスする.
 */
export default function ConfirmDialog({ message, okLabel = 'OK', onOk, onCancel }) {
  const okRef = useRef(null)
  const onCancelRef = useRef(onCancel)
  const messageId = useId()

  useEffect(() => {
    onCancelRef.current = onCancel
  }, [onCancel])

  useEffect(() => {
    okRef.current?.focus()
    const onKey = (e) => {
      if (e.key === 'Escape') onCancelRef.current()
    }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [])

  // body の直下に出して、カードの重なりやクリック処理の影響を受けないようにする
  return createPortal(
    <div
      className="modal-backdrop"
      onClick={(e) => {
        if (e.target === e.currentTarget) onCancel()
      }}
    >
      <div className="modal" role="alertdialog" aria-modal="true" aria-labelledby={messageId}>
        <p className="modal-message" id={messageId}>
          {message}
        </p>
        <div className="modal-actions">
          <button type="button" className="btn btn-ghost" onClick={onCancel}>
            キャンセル
          </button>
          <button type="button" className="btn btn-danger" ref={okRef} onClick={onOk}>
            {okLabel}
          </button>
        </div>
      </div>
    </div>,
    document.body,
  )
}
