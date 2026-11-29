import { useState } from 'react'
import { useAuth } from '../auth/useAuth.js'

/**
 * S03 ホーム（仮）. ログインできたことを確認するための画面.
 * 投稿フォーム・タイムライン（F05・F07）は今後実装する。
 */
export default function HomePage() {
  const { user, logout } = useAuth()
  const [loggingOut, setLoggingOut] = useState(false)
  const [error, setError] = useState('')

  const handleLogout = async () => {
    setError('')
    setLoggingOut(true)
    try {
      // 成功して user が null になると RequireAuth が S01 へリダイレクトする
      await logout()
    } catch {
      setError('ログアウトに失敗しました。通信状態を確認して、もう一度お試しください')
      setLoggingOut(false)
    }
  }

  return (
    <main className="auth-wrap">
      <section className="auth-card success-card">
        <div className="brand">RaiseTimeLine</div>
        <div className="success-icon" aria-hidden="true">
          ✓
        </div>
        <h1>ログイン成功</h1>
        <p className="welcome">
          <b>{user.displayName}</b> さん（@{user.handle}）としてログインしています。
        </p>
        <p className="muted">タイムラインは今後実装します。</p>
        {error && (
          <p className="form-error" role="alert">
            {error}
          </p>
        )}
        <button
          className="btn btn-outline btn-block"
          type="button"
          onClick={handleLogout}
          disabled={loggingOut}
        >
          {loggingOut ? 'ログアウト中…' : 'ログアウト'}
        </button>
      </section>
    </main>
  )
}
