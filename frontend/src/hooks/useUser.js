import axios from 'axios'
import { useEffect, useState } from 'react'
import { statusOf } from '../api/errors.js'
import { fetchUser } from '../api/userApi.js'

/**
 * handle のユーザー（プロフィール）を取得する. S05・S07 のヘッダーで使う.
 *
 * @returns status は loading / ready / notFound（S09 を表示） / error（「再試行」を表示）.
 *   setUser でフォロー操作の結果などを反映する
 */
export function useUser(handle) {
  const [status, setStatus] = useState('loading')
  const [user, setUser] = useState(null)
  const [reloadKey, setReloadKey] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    fetchUser(handle, controller.signal).then(
      (u) => {
        setUser(u)
        setStatus('ready')
      },
      (err) => {
        if (axios.isCancel(err)) return
        // 401 はログイン切れとして S01 へ移る
        if (statusOf(err) !== 401) setStatus(statusOf(err) === 404 ? 'notFound' : 'error')
      },
    )
    return () => controller.abort()
  }, [handle, reloadKey])

  const retry = () => {
    setStatus('loading')
    setReloadKey((k) => k + 1)
  }

  return { status, user, setUser, retry }
}
