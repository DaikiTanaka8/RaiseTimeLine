import { useCallback, useEffect, useMemo, useState } from 'react'
import * as authApi from '../api/authApi.js'
import { setAuthFailureHandler } from '../api/client.js'
import { AuthContext } from './AuthContext.js'

/**
 * ログイン状態を管理する.
 * 起動時に GET /auth/me でログイン中か確認する（アクセストークンが切れていれば client.js が自動で再発行する）。
 */
export default function AuthProvider({ children }) {
  const [user, setUser] = useState(null)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    // 再発行に失敗したらログイン切れとして扱う（RequireAuth が S01 へリダイレクトする）
    setAuthFailureHandler(() => setUser(null))

    let active = true
    authApi
      .fetchMe()
      .then((me) => {
        if (active) setUser(me)
      })
      .catch(() => {
        // 401（未ログイン）。user は null のまま
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => {
      active = false
    }
  }, [])

  const login = useCallback(async (values) => {
    setUser(await authApi.login(values))
  }, [])

  const signup = useCallback(async (values) => {
    setUser(await authApi.signup(values))
  }, [])

  /**
   * ログアウトする. 失敗したらエラーを投げ、ログイン状態のままにする
   * （サーバーのリフレッシュトークンが残っているのに画面だけログアウトしたように見せないため）.
   */
  const logout = useCallback(async () => {
    await authApi.logout()
    setUser(null)
  }, [])

  /** 自分の情報の一部を書き換える（プロフィール編集の後にナビの表示名などを更新する. F04）. */
  const updateUser = useCallback((patch) => {
    setUser((prev) => (prev ? { ...prev, ...patch } : prev))
  }, [])

  const value = useMemo(
    () => ({ user, loading, login, signup, logout, updateUser }),
    [user, loading, login, signup, logout, updateUser],
  )
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
