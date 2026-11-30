import axios from 'axios'
import { useCallback, useEffect, useRef, useState } from 'react'

const idOf = (item) => item.id

/**
 * カーソル方式の一覧（20 件ずつ）の状態をまとめて扱う. タイムライン・プロフィールの投稿・フォロー一覧で使う.
 *
 * マウント時に先頭ページを読み込み、loadMore で続きを読み込む. 先頭から読み直すときは、
 * 使う側のコンポーネントを key で作り直す（状態を確実に初期化するため）.
 *
 * @param fetchPage (cursor, signal) => Promise<{ items, nextCursor }>. 毎回作り直さないよう useCallback で包む
 * @param options.onFirstPage 先頭ページを受け取ったときに呼ぶ（タイムラインの newestCursor など）
 * @param options.keyOf 重複を除くためのキー（既定は id）
 * @returns status は loading（読み込み中）/ idle（続きあり）/ done（末尾まで読んだ）/ error（失敗）
 */
export function useCursorList(fetchPage, { onFirstPage, keyOf = idOf } = {}) {
  const [items, setItems] = useState([])
  const [nextCursor, setNextCursor] = useState(null)
  const [status, setStatus] = useState('loading')
  const [loadedFirstPage, setLoadedFirstPage] = useState(false)
  const loadingRef = useRef(true)
  const controllerRef = useRef(null)
  const optionsRef = useRef({ onFirstPage, keyOf })

  useEffect(() => {
    optionsRef.current = { onFirstPage, keyOf }
  })

  /**
   * 1 ページ読み込んで結果を反映する. cursor が null なら先頭ページ.
   * 状態の更新は応答を受け取った後（then の中）だけで行う.
   */
  const load = useCallback(
    (cursor) => {
      controllerRef.current?.abort()
      const controller = new AbortController()
      controllerRef.current = controller
      loadingRef.current = true
      return fetchPage(cursor, controller.signal)
        .then(
          (page) => {
            const key = optionsRef.current.keyOf
            setItems((prev) => {
              if (!cursor) return page.items
              // カーソル方式なので通常は重複しないが、念のため除く
              const seen = new Set(prev.map(key))
              return [...prev, ...page.items.filter((item) => !seen.has(key(item)))]
            })
            setNextCursor(page.nextCursor)
            if (!cursor) {
              optionsRef.current.onFirstPage?.(page)
              setLoadedFirstPage(true)
            }
            setStatus(page.nextCursor ? 'idle' : 'done')
          },
          (err) => {
            // 画面を離れた・作り直したことによる中断は無視する
            if (!axios.isCancel(err)) setStatus('error')
          },
        )
        .finally(() => {
          if (controllerRef.current === controller) loadingRef.current = false
        })
    },
    [fetchPage],
  )

  // 最初のページ
  useEffect(() => {
    load(null)
    return () => controllerRef.current?.abort()
  }, [load])

  const loadMore = useCallback(() => {
    if (loadingRef.current || status !== 'idle') return
    setStatus('loading')
    load(nextCursor)
  }, [load, nextCursor, status])

  const retry = () => {
    setStatus('loading')
    // 最初のページで失敗した場合は先頭から
    load(loadedFirstPage ? nextCursor : null)
  }

  return { items, setItems, status, loadedFirstPage, loadMore, retry }
}
