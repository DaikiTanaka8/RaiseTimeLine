/** 読み込みに失敗したときの表示と「再試行」ボタン. */
export default function LoadError({ onRetry }) {
  return (
    <div className="list-error" role="alert">
      <p>読み込めませんでした</p>
      <button type="button" className="btn btn-outline" onClick={onRetry}>
        再試行
      </button>
    </div>
  )
}
