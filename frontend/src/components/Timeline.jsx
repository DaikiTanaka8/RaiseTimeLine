import axios from 'axios'
import { useCallback, useEffect, useImperativeHandle, useRef, useState } from 'react'
import { fetchTimeline } from '../api/postApi.js'
import { useNewPostsCount } from '../hooks/useNewPostsCount.js'
import { useToast } from '../toast/useToast.js'
import InfiniteScrollSentinel from './InfiniteScrollSentinel.jsx'
import NewPostsBanner from './NewPostsBanner.jsx'
import PostCard from './PostCard.jsx'

const PAGE_SIZE = 20

/** id が重複しないように後ろへつなげる（念のため. カーソル方式なので通常は重複しない）. */
function appendUnique(items, more) {
  const seen = new Set(items.map((p) => p.id))
  return [...items, ...more.filter((p) => !seen.has(p.id))]
}

/**
 * タイムライン（F07）. 新しい順に 20 件ずつ表示し、末尾までスクロールすると次を読み込む.
 *
 * タブの切り替え・先頭からの再取得は、親が key を変えて作り直すことで行う（状態を確実に初期化するため）.
 * 新着件数を定期的に確認し、あれば上部にバナーを出す（押すと onReload）.
 *
 * ref で prepend(post) を公開する（自分が投稿した直後に先頭へ追加するため）.
 * いいね（F11）の結果は一覧の該当投稿に反映し、削除済みの投稿は一覧から除く.
 */
export default function Timeline({ tab, onReload, ref }) {
  const showToast = useToast()
  const [items, setItems] = useState([])
  const [nextCursor, setNextCursor] = useState(null)
  const [newestCursor, setNewestCursor] = useState(null)
  // loading: 読み込み中 / idle: 続きあり / done: 末尾まで読んだ / error: 失敗
  const [status, setStatus] = useState('loading')
  const [loadedFirstPage, setLoadedFirstPage] = useState(false)
  const loadingRef = useRef(true)
  const controllerRef = useRef(null)

  const newCount = useNewPostsCount(tab, newestCursor, loadedFirstPage)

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
      return fetchTimeline(tab, cursor, controller.signal)
        .then(
          (page) => {
            setItems((prev) => (cursor ? appendUnique(prev, page.items) : page.items))
            setNextCursor(page.nextCursor)
            if (!cursor) {
              setNewestCursor(page.newestCursor)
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
    [tab],
  )

  // 最初のページ. key が変わると作り直されるので、マウント時に 1 回だけ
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
    // 最初のページで失敗した場合は先頭から（newestCursor も決め直す）
    load(loadedFirstPage ? nextCursor : null)
  }

  /** 1 件の投稿の一部（いいね数など）を書き換える. */
  const updatePost = (id, patch) =>
    setItems((prev) => prev.map((p) => (p.id === id ? { ...p, ...patch } : p)))

  const removePost = (id) => {
    setItems((prev) => prev.filter((p) => p.id !== id))
    showToast('投稿が見つかりません', 'error')
  }

  useImperativeHandle(
    ref,
    () => ({
      prepend(post) {
        setItems((prev) => [post, ...prev.filter((p) => p.id !== post.id)])
      },
    }),
    [],
  )

  return (
    <div className="timeline">
      <NewPostsBanner count={newCount} onClick={onReload} />

      {items.map((post) => (
        <PostCard
          key={post.id}
          post={post}
          onChange={(patch) => updatePost(post.id, patch)}
          onGone={() => removePost(post.id)}
        />
      ))}

      {status === 'idle' && <InfiniteScrollSentinel onReach={loadMore} itemCount={items.length} />}
      {status === 'loading' && <div className="spinner" role="status" aria-label="読み込み中" />}
      {status === 'error' && (
        <div className="list-error" role="alert">
          <p>読み込めませんでした</p>
          <button type="button" className="btn btn-outline" onClick={retry}>
            再試行
          </button>
        </div>
      )}
      {status === 'done' && items.length === 0 && (
        <div className="empty">
          <p>{tab === 'all' ? 'まだ投稿がありません' : 'ユーザーを探してフォローしてみましょう'}</p>
        </div>
      )}
      {status === 'done' && items.length > PAGE_SIZE && <p className="list-end">これ以上はありません</p>}
    </div>
  )
}
