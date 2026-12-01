import { useCallback, useImperativeHandle, useState } from 'react'
import { Link } from 'react-router'
import { fetchTimeline } from '../api/postApi.js'
import { useCursorList } from '../hooks/useCursorList.js'
import { useNewPostsCount } from '../hooks/useNewPostsCount.js'
import { useToast } from '../toast/useToast.js'
import ListStatus from './ListStatus.jsx'
import NewPostsBanner from './NewPostsBanner.jsx'
import PostCard from './PostCard.jsx'

/**
 * タイムライン（F07）. 新しい順に 20 件ずつ表示し、末尾までスクロールすると次を読み込む.
 *
 * タブの切り替え・先頭からの再取得は、親が key を変えて作り直すことで行う（状態を確実に初期化するため）.
 * 新着件数を定期的に確認し、あれば上部にバナーを出す（押すと onReload）.
 *
 * ref で prepend(post) を公開する（自分が投稿した直後に先頭へ追加するため）.
 * いいね（F11）・編集（F06）の結果は一覧の該当投稿に反映し、削除した・削除済みの投稿は一覧から除く.
 */
export default function Timeline({ tab, onReload, ref }) {
  const showToast = useToast()
  const [newestCursor, setNewestCursor] = useState(null)

  const fetchPage = useCallback((cursor, signal) => fetchTimeline(tab, cursor, signal), [tab])
  const { items, setItems, status, loadedFirstPage, loadMore, retry } = useCursorList(fetchPage, {
    onFirstPage: (page) => setNewestCursor(page.newestCursor),
  })

  const newCount = useNewPostsCount(tab, newestCursor, loadedFirstPage)

  /** 1 件の投稿の一部（いいね数など）を書き換える. */
  const updatePost = (id, patch) =>
    setItems((prev) => prev.map((p) => (p.id === id ? { ...p, ...patch } : p)))

  const deletePost = (id) => setItems((prev) => prev.filter((p) => p.id !== id))

  const removePost = (id) => {
    deletePost(id)
    showToast('投稿が見つかりません', 'error')
  }

  useImperativeHandle(
    ref,
    () => ({
      prepend(post) {
        setItems((prev) => [post, ...prev.filter((p) => p.id !== post.id)])
      },
    }),
    [setItems],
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
          onDeleted={() => deletePost(post.id)}
        />
      ))}

      <ListStatus
        status={status}
        itemCount={items.length}
        onLoadMore={loadMore}
        onRetry={retry}
        emptyMessage={tab === 'all' ? 'まだ投稿がありません' : 'ユーザーを探してフォローしてみましょう'}
        emptyAction={
          tab === 'following' && (
            <Link className="btn btn-primary" to="/search">
              ユーザーを探す
            </Link>
          )
        }
      />
    </div>
  )
}
