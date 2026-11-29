import { useState } from 'react'
import { NavLink, Outlet } from 'react-router'
import { useAuth } from '../auth/useAuth.js'
import Avatar from './Avatar.jsx'
import { HomeIcon, LogoutIcon } from './Icons.jsx'

/**
 * ログイン後の画面の共通レイアウト（左のナビゲーション＋中央のメイン）.
 * 「ユーザーを探す」「プロフィール」は各画面（S08・S05）の実装時にナビへ追加する.
 */
export default function AppLayout() {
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
    <div className="layout">
      <aside className="sidebar">
        <NavLink className="brand" to="/">
          RaiseTimeLine
        </NavLink>
        <nav className="nav" aria-label="メインナビゲーション">
          <NavLink to="/" end aria-label="ホーム">
            <HomeIcon />
            <span>ホーム</span>
          </NavLink>
          {/* 狭い画面では文字を隠すので aria-label でも名前を付ける */}
          <button type="button" onClick={handleLogout} disabled={loggingOut} aria-label="ログアウト">
            <LogoutIcon />
            <span>{loggingOut ? 'ログアウト中…' : 'ログアウト'}</span>
          </button>
        </nav>
        {error && (
          <p className="form-error sidebar-error" role="alert">
            {error}
          </p>
        )}
        <div className="me-chip">
          <Avatar user={user} size="sm" />
          <span>
            <b>{user.displayName}</b>
            <small>@{user.handle}</small>
          </span>
        </div>
      </aside>
      <main className="main">
        <Outlet />
      </main>
    </div>
  )
}
