import { useCallback } from 'react'
import { fetchUserPosts } from '../api/userApi.js'
import { useCursorList } from '../hooks/useCursorList.js'
import { useToast } from '../toast/useToast.js'
import ListStatus from './ListStatus.jsx'
import PostCard from './PostCard.jsx'

/**
 * プロフィール（S05）の投稿一覧（F03）. そのユーザーの投稿を新しい順に 20 件ずつ表示する（無限スクロール）.
 * いいね（F11）・編集（F06）の結果は一覧の該当投稿に反映し、削除した・削除済みの投稿は一覧から除く.
 */
export default function UserPostList({ handle }) {
  const showToast = useToast()
  const fetchPage = useCallback(
    (cursor, signal) => fetchUserPosts(handle, cursor, signal),
    [handle],
  )
  const { items, setItems, status, loadMore, retry } = useCursorList(fetchPage)

  const updatePost = (id, patch) =>
    setItems((prev) => prev.map((p) => (p.id === id ? { ...p, ...patch } : p)))

  const deletePost = (id) => setItems((prev) => prev.filter((p) => p.id !== id))

  const removePost = (id) => {
    deletePost(id)
    showToast('投稿が見つかりません', 'error')
  }

  return (
    <div className="timeline">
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
        emptyMessage="まだ投稿がありません"
      />
    </div>
  )
}
