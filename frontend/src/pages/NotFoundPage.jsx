import { Link } from 'react-router'

/**
 * S09 エラー（404）. 存在しない URL や、削除された投稿を開いたときに表示する.
 *
 * @param embedded true ならログイン後のレイアウトの中（投稿詳細など）に表示する
 */
export default function NotFoundPage({ embedded = false }) {
  const content = (
    <div className="not-found">
      <p className="not-found-code">404</p>
      <h1>ページが見つかりません</h1>
      <p>URL が間違っているか、投稿が削除された可能性があります。</p>
      <Link className="btn btn-primary" to="/">
        ホームへ戻る
      </Link>
    </div>
  )
  return embedded ? content : <main className="not-found-wrap">{content}</main>
}
