import axios from 'axios'
import { useEffect, useState } from 'react'
import { useLocation, useNavigate, useParams } from 'react-router'
import { fetchComments } from '../api/commentApi.js'
import { statusOf } from '../api/errors.js'
import { fetchPost } from '../api/postApi.js'
import CommentCard from '../components/CommentCard.jsx'
import CommentComposer from '../components/CommentComposer.jsx'
import { BackIcon } from '../components/Icons.jsx'
import PostCard from '../components/PostCard.jsx'
import { useToast } from '../toast/useToast.js'
import NotFoundPage from './NotFoundPage.jsx'

/** id が重複しないように後ろへつなげる. */
function appendUnique(items, more) {
  const seen = new Set(items.map((c) => c.id))
  return [...items, ...more.filter((c) => !seen.has(c.id))]
}

/** URL の id が変わったら作り直す（状態を確実に初期化するため）. */
export default function PostDetailRoute() {
  const { id } = useParams()
  return <PostDetailPage key={id} id={id} />
}

/**
 * S04 投稿詳細（F08）. 投稿・コメント入力（F09）・コメント一覧（古い順. 編集削除は F10）.
 * 自分の投稿は編集・削除できる（F06）. 削除したらホーム（S03）へ戻る.
 * 投稿とコメント 1 ページ目は並行して取得する. 閲覧数は数えない・表示しない.
 */
function PostDetailPage({ id }) {
  const navigate = useNavigate()
  const location = useLocation()
  const showToast = useToast()
  // loading: 読み込み中 / ready: 表示中 / notFound: 投稿がない（S09） / error: 失敗
  const [status, setStatus] = useState('loading')
  const [reloadKey, setReloadKey] = useState(0)
  const [post, setPost] = useState(null)
  const [comments, setComments] = useState([])
  const [nextCursor, setNextCursor] = useState(null)
  // 「さらに読み込む」の状態. idle / loading / error
  const [moreStatus, setMoreStatus] = useState('idle')

  useEffect(() => {
    const controller = new AbortController()
    Promise.all([fetchPost(id, controller.signal), fetchComments(id, null, controller.signal)]).then(
      ([p, page]) => {
        setPost(p)
        setComments(page.items)
        setNextCursor(page.nextCursor)
        setStatus('ready')
      },
      (err) => {
        if (axios.isCancel(err)) return
        // 401 はログイン切れとして S01 へ移る
        if (statusOf(err) !== 401) setStatus(statusOf(err) === 404 ? 'notFound' : 'error')
      },
    )
    return () => controller.abort()
  }, [id, reloadKey])

  const retry = () => {
    setStatus('loading')
    setReloadKey((k) => k + 1)
  }

  // 履歴があれば 1 つ前へ（タイムラインに戻る）、URL を直接開いたときはホームへ
  const goBack = () => (location.key !== 'default' ? navigate(-1) : navigate('/'))

  const postGone = () => {
    setStatus('notFound')
    showToast('投稿が見つかりません', 'error')
  }

  const loadMore = () => {
    setMoreStatus('loading')
    fetchComments(id, nextCursor).then(
      (page) => {
        setComments((prev) => appendUnique(prev, page.items))
        setNextCursor(page.nextCursor)
        setMoreStatus('idle')
      },
      (err) => {
        if (statusOf(err) === 404) postGone()
        else setMoreStatus('error')
      },
    )
  }

  const changeCommentCount = (delta) =>
    setPost((p) => ({ ...p, commentCount: Math.max(0, p.commentCount + delta) }))

  const handleCreated = (comment) => {
    // 古い順なので末尾に追加する. 続きが未読み込みのときは「さらに読み込む」で出てくる
    if (!nextCursor) setComments((prev) => appendUnique(prev, [comment]))
    changeCommentCount(1)
    showToast('コメントしました')
  }

  const handleUpdated = (comment) =>
    setComments((prev) => prev.map((c) => (c.id === comment.id ? comment : c)))

  const handleRemoved = (commentId) => {
    setComments((prev) => prev.filter((c) => c.id !== commentId))
    changeCommentCount(-1)
  }

  if (status === 'notFound') return <NotFoundPage embedded />

  return (
    <>
      <header className="page-head">
        <button type="button" className="icon-btn back" aria-label="戻る" onClick={goBack}>
          <BackIcon />
        </button>
        <h1>投稿</h1>
      </header>

      {status === 'loading' && <div className="spinner" role="status" aria-label="読み込み中" />}
      {status === 'error' && (
        <div className="list-error" role="alert">
          <p>読み込めませんでした</p>
          <button type="button" className="btn btn-outline" onClick={retry}>
            再試行
          </button>
        </div>
      )}

      {status === 'ready' && (
        <>
          <PostCard
            post={post}
            mode="detail"
            onChange={(patch) => setPost((p) => ({ ...p, ...patch }))}
            onGone={postGone}
            onDeleted={() => navigate('/', { replace: true })}
          />
          <CommentComposer postId={post.id} onCreated={handleCreated} onPostGone={postGone} />
          <h2 className="section-title">コメント</h2>
          {comments.map((c) => (
            <CommentCard key={c.id} comment={c} onUpdated={handleUpdated} onRemoved={handleRemoved} />
          ))}
          {comments.length === 0 && !nextCursor && (
            <div className="empty">
              <p>まだコメントはありません。最初のコメントを書いてみましょう</p>
            </div>
          )}
          {nextCursor && (
            <div className="load-more">
              {moreStatus === 'error' && <p role="alert">読み込めませんでした</p>}
              <button
                type="button"
                className="btn-link"
                onClick={loadMore}
                disabled={moreStatus === 'loading'}
              >
                {moreStatus === 'loading'
                  ? '読み込み中…'
                  : moreStatus === 'error'
                    ? '再試行'
                    : 'さらに読み込む'}
              </button>
            </div>
          )}
        </>
      )}
    </>
  )
}
