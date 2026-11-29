import { useState } from 'react'
import { useAuth } from '../auth/useAuth.js'

/**
 * S03 ホーム（仮）. ログインできたことを確認するための画面.
 * 投稿フォーム・タイムライン（F05・F07）は今後実装する。
 */
export default function HomePage() {
  const { user, logout } = useAuth()
  const [loggingOut, setLoggingOut] = useState(false)

  const handleLogout = async () => {
    setLoggingOut(true)
    // user が null になると RequireAuth が S01 へリダイレクトする
    await logout()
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
