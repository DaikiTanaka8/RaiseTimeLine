import { useState } from 'react'
import { Link, NavLink, Outlet, useMatch } from 'react-router'
import { useAuth } from '../auth/useAuth.js'
import { profilePath } from '../utils/user.js'
import Avatar from './Avatar.jsx'
import { HomeIcon, LogoutIcon, SearchIcon, UserIcon } from './Icons.jsx'

/**
 * ログイン後の画面の共通レイアウト（左のナビゲーション＋中央のメイン）.
 */
export default function AppLayout() {
  const { user, logout } = useAuth()
  const myProfile = profilePath(user.handle)
  // プロフィール編集（S06）を開いている間も「プロフィール」を選択中にする
  const editingProfile = useMatch('/settings/profile')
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
          <NavLink to="/search" aria-label="ユーザーを探す">
            <SearchIcon />
            <span>ユーザーを探す</span>
          </NavLink>
          <NavLink
            to={myProfile}
            aria-label="プロフィール"
            className={({ isActive }) => (isActive || editingProfile ? 'active' : undefined)}
          >
            <UserIcon />
            <span>プロフィール</span>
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
        <Link className="me-chip" to={myProfile}>
          <Avatar user={user} size="sm" />
          <span>
            <b>{user.displayName}</b>
            <small>@{user.handle}</small>
          </span>
        </Link>
      </aside>
      <main className="main">
        <Outlet />
      </main>
    </div>
  )
}
