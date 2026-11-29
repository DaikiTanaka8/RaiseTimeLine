import { useEffect, useRef } from 'react'

/**
 * 一覧の末尾に置く目印. 画面の下端から 200px 以内に入ったら onReach を呼ぶ（無限スクロール）.
 *
 * 読み込み後も目印が見えたまま（1 ページが画面より短い）だと交差状態が変わらず通知が来ないため、
 * 件数（itemCount）が変わるたびに監視し直して、まだ見えていれば続けて読み込む.
 */
export default function InfiniteScrollSentinel({ onReach, itemCount }) {
  const ref = useRef(null)
  const onReachRef = useRef(onReach)

  useEffect(() => {
    onReachRef.current = onReach
  }, [onReach])

  useEffect(() => {
    const el = ref.current
    if (!el) return undefined
    const observer = new IntersectionObserver(
      (entries) => {
        if (entries.some((entry) => entry.isIntersecting)) onReachRef.current()
      },
      { rootMargin: '200px' },
    )
    observer.observe(el)
    return () => observer.disconnect()
  }, [itemCount])

  return <div ref={ref} className="list-sentinel" aria-hidden="true" />
}
