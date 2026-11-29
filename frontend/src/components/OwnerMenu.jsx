import { useEffect, useRef, useState } from 'react'
import { MoreIcon } from './Icons.jsx'

/**
 * 本人用の [⋯] メニュー（編集／削除）. 本人かどうかは呼び出し側で判定して、本人のときだけ表示する.
 * ※ 表示を隠すのは見た目だけで、本人確認は API 側で必ず行う（他人なら 403）.
 * メニューの外をクリック・Esc で閉じる.
 */
export default function OwnerMenu({ onEdit, onDelete }) {
  const [open, setOpen] = useState(false)
  const wrapRef = useRef(null)

  useEffect(() => {
    if (!open) return undefined
    const onPointerDown = (e) => {
      if (!wrapRef.current?.contains(e.target)) setOpen(false)
    }
    const onKey = (e) => {
      if (e.key === 'Escape') setOpen(false)
    }
    document.addEventListener('pointerdown', onPointerDown)
    document.addEventListener('keydown', onKey)
    return () => {
      document.removeEventListener('pointerdown', onPointerDown)
      document.removeEventListener('keydown', onKey)
    }
  }, [open])

  const choose = (action) => () => {
    setOpen(false)
    action()
  }

  return (
    <div className="menu-wrap" ref={wrapRef}>
      <button
        type="button"
        className="icon-btn"
        aria-label="メニュー"
        aria-haspopup="menu"
        aria-expanded={open}
        onClick={() => setOpen((v) => !v)}
      >
        <MoreIcon />
      </button>
      {open && (
        <div className="menu" role="menu">
          <button type="button" role="menuitem" onClick={choose(onEdit)}>
            編集
          </button>
          <button type="button" role="menuitem" className="danger" onClick={choose(onDelete)}>
            削除
          </button>
        </div>
      )}
    </div>
  )
}
