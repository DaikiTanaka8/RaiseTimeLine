import { useEffect, useRef, useState } from 'react'
import { countNewPosts } from '../api/postApi.js'

/** 新着件数を確認する間隔（F07）. */
export const POLL_INTERVAL_MS = 30_000

/**
 * タイムラインの新着件数を定期的に確認する（F07）.
 *
 * - 30 秒ごと。ブラウザのタブが裏にある間は確認しない
 * - タブが表に戻ったとき、すぐに 1 回確認する
 * - 失敗しても何も表示しない（次の確認で取り直す。401 は client.js が再発行・ログイン切れを処理する）
 *
 * @param {string} tab 'all' | 'following'
 * @param {string|null} since タイムラインの newestCursor（null なら自分以外の全投稿が対象）
 * @param {boolean} enabled 最初のページを読み込めてから true にする
 * @returns {number} 新着件数（最大 100）
 */
export function useNewPostsCount(tab, since, enabled) {
  const [count, setCount] = useState(0)
  const inFlight = useRef(false)

  useEffect(() => {
    if (!enabled) return undefined
    const controller = new AbortController()

    const check = async () => {
      if (document.hidden || inFlight.current) return
      inFlight.current = true
      try {
        const n = await countNewPosts(tab, since, controller.signal)
        if (!controller.signal.aborted) setCount(n)
      } catch {
        // 何もしない
      } finally {
        inFlight.current = false
      }
    }

    const onVisibilityChange = () => {
      if (!document.hidden) check()
    }

    const timer = setInterval(check, POLL_INTERVAL_MS)
    document.addEventListener('visibilitychange', onVisibilityChange)
    return () => {
      controller.abort()
      inFlight.current = false
      clearInterval(timer)
      document.removeEventListener('visibilitychange', onVisibilityChange)
    }
  }, [tab, since, enabled])

  return count
}
