import { useEffect, useRef } from 'react'
import { createPortal } from 'react-dom'
import { CloseIcon } from './Icons.jsx'

/**
 * 画像の拡大表示（prototype の lightbox）. Esc・背景のクリック・× で閉じる.
 */
export default function ImageLightbox({ src, onClose }) {
  const closeRef = useRef(null)
  const onCloseRef = useRef(onClose)

  useEffect(() => {
    onCloseRef.current = onClose
  }, [onClose])

  useEffect(() => {
    closeRef.current?.focus()
    const onKey = (e) => {
      if (e.key === 'Escape') onCloseRef.current()
    }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [])

  // body の直下に出して、カードのクリック処理（詳細への移動）の影響を受けないようにする
  return createPortal(
    <div
      className="modal-backdrop lightbox"
      role="dialog"
      aria-modal="true"
      aria-label="画像の拡大表示"
      onClick={(e) => {
        if (e.target.tagName !== 'IMG') onClose()
      }}
    >
      <button type="button" className="lightbox-close" ref={closeRef} aria-label="閉じる">
        <CloseIcon />
      </button>
      <img className="lightbox-img" src={src} alt="拡大画像" />
    </div>,
    document.body,
  )
}
