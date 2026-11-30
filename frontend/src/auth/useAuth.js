import { useContext } from 'react'
import { AuthContext } from './AuthContext.js'

/** ログイン状態と操作（login・signup・logout・updateUser）を取り出す. */
export function useAuth() {
  const value = useContext(AuthContext)
  if (!value) {
    throw new Error('useAuth は AuthProvider の中で使ってください')
  }
  return value
}
