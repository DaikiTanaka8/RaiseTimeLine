import { createContext } from 'react'

/**
 * ログイン状態.
 * - user: ログイン中の自分（GET /auth/me の内容）。未ログインなら null
 * - loading: 起動時のログイン確認中なら true
 */
export const AuthContext = createContext(null)
