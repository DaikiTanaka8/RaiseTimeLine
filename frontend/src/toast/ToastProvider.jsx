import { useCallback, useEffect, useRef, useState } from 'react'
import { ToastContext } from './ToastContext.js'

/** 表示している時間（ミリ秒）. 消えるアニメーションの時間は含まない. */
const SHOW_MS = 3200
const FADE_MS = 300

/**
 * トーストの表示（prototype の toast と同じ見た目）. 画面下の中央に積み重ねて表示する.
 * エラーは role="alert"、それ以外は role="status" で読み上げる.
 */
export default function ToastProvider({ children }) {
  const [toasts, setToasts] = useState([])
  const nextId = useRef(0)
  const timers = useRef(new Set())

  // 画面を閉じるときにタイマーを止める
  useEffect(() => {
    const set = timers.current
    return () => set.forEach(clearTimeout)
  }, [])

  const showToast = useCallback((message, type = 'info') => {
    const later = (fn, ms) => {
      const t = setTimeout(() => {
        timers.current.delete(t)
        fn()
      }, ms)
      timers.current.add(t)
    }
    const id = ++nextId.current
    setToasts((prev) => [...prev, { id, message, type, shown: false }])
    // 追加した次のフレームで show を付けてフェードインさせる
    requestAnimationFrame(() =>
      setToasts((prev) => prev.map((t) => (t.id === id ? { ...t, shown: true } : t))),
    )
    later(() => {
      setToasts((prev) => prev.map((t) => (t.id === id ? { ...t, shown: false } : t)))
      later(() => setToasts((prev) => prev.filter((t) => t.id !== id)), FADE_MS)
    }, SHOW_MS)
  }, [])

  return (
    <ToastContext.Provider value={showToast}>
      {children}
      <div id="toast-area">
        {toasts.map((t) => (
          <div
            key={t.id}
            className={`toast${t.type === 'error' ? ' error' : ''}${t.shown ? ' show' : ''}`}
            role={t.type === 'error' ? 'alert' : 'status'}
          >
            {t.message}
          </div>
        ))}
      </div>
    </ToastContext.Provider>
  )
}
