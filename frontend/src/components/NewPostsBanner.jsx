import { ArrowUpIcon } from './Icons.jsx'

/** サーバーが数える新着件数の上限（docs/API設計.md）. */
const MAX_COUNT = 100

/**
 * 新着バナー（F07）. 一覧の上に重ねて表示し、押すと最上部へ移動して最新を読み込む.
 * 件数が 0 のときは何も表示しない.
 */
export default function NewPostsBanner({ count, onClick }) {
  if (count <= 0) return null
  const label = count >= MAX_COUNT ? `${MAX_COUNT}件以上` : `${count}件`
  return (
    <div className="new-posts-wrap">
      <button type="button" className="new-posts-banner" onClick={onClick}>
        <ArrowUpIcon />
        {label}の最新投稿があります
      </button>
    </div>
  )
}
