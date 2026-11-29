import { Navigate, Outlet } from 'react-router'
import { useAuth } from '../auth/useAuth.js'
import Loading from './Loading.jsx'

/** ログインが必要な画面. 未ログインなら S01 ログインへ. */
export default function RequireAuth() {
  const { user, loading } = useAuth()
  if (loading) return <Loading />
  return user ? <Outlet /> : <Navigate to="/login" replace />
}
