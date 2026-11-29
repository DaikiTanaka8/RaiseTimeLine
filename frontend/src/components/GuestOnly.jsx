import { Navigate, Outlet } from 'react-router'
import { useAuth } from '../auth/useAuth.js'
import Loading from './Loading.jsx'

/** 未ログインのときだけ開ける画面（S01・S02）. ログイン済みなら S03 ホームへ. */
export default function GuestOnly() {
  const { user, loading } = useAuth()
  if (loading) return <Loading />
  return user ? <Navigate to="/" replace /> : <Outlet />
}
