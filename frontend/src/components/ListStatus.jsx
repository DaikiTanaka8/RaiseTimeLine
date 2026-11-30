import InfiniteScrollSentinel from './InfiniteScrollSentinel.jsx'

const PAGE_SIZE = 20

/**
 * カーソル方式の一覧の末尾に置く表示（useCursorList の status に対応）.
 * 続きがあれば無限スクロールの目印、読み込み中はスピナー、失敗時は「再試行」、0 件なら emptyMessage を出す.
 */
export default function ListStatus({ status, itemCount, onLoadMore, onRetry, emptyMessage }) {
  return (
    <>
      {status === 'idle' && <InfiniteScrollSentinel onReach={onLoadMore} itemCount={itemCount} />}
      {status === 'loading' && <div className="spinner" role="status" aria-label="読み込み中" />}
      {status === 'error' && (
        <div className="list-error" role="alert">
          <p>読み込めませんでした</p>
          <button type="button" className="btn btn-outline" onClick={onRetry}>
            再試行
          </button>
        </div>
      )}
      {status === 'done' && itemCount === 0 && (
        <div className="empty">
          <p>{emptyMessage}</p>
        </div>
      )}
      {status === 'done' && itemCount > PAGE_SIZE && <p className="list-end">これ以上はありません</p>}
    </>
  )
}
