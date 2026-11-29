import axios from 'axios'

/**
 * API 呼び出し用の axios.
 *
 * ログイン Cookie（HttpOnly）はブラウザが自動で送るので、JavaScript ではトークンを扱わない。
 * アクセストークンの期限切れで 401 になったら、POST /auth/refresh で再発行して元のリクエストを 1 回だけ送り直す。
 */
export const api = axios.create({ baseURL: '/api' })

/** 401 でも再発行を試さない API（ログイン操作そのもの）. */
const NO_REFRESH_URLS = ['/auth/login', '/auth/signup', '/auth/refresh', '/auth/logout']

/** 実行中の再発行. 同時に複数の 401 が来ても再発行は 1 回だけにする（同じリフレッシュトークンは 1 回しか使えないため）. */
let refreshing = null

/** タブをまたいで再発行を 1 つずつ行うためのロック名（Web Locks API）. */
const REFRESH_LOCK = 'raisetimeline-refresh'


/** 再発行に失敗した（＝ログイン切れ）ときに呼ぶ処理. AuthProvider が設定する. */
let onAuthFailure = () => {}

export function setAuthFailureHandler(handler) {
  onAuthFailure = handler
}

// サーバーは JSON 限定（強制ログアウト対策）なので、空のボディ {} を JSON で送る
const postRefresh = () => api.post('/auth/refresh', {})

/**
 * 再発行する. 同じタブ内では Promise を共有し、タブ間では Web Locks API で順番に実行する.
 * 別のタブが先に再発行していても、ロックを待つ間に Cookie が新しいものに置き換わっているので、
 * 後のタブはその新しいリフレッシュトークンで再発行できる（古いトークンで失敗しない）.
 */
function refreshOnce() {
  if (!refreshing) {
    const run = navigator.locks
      ? navigator.locks.request(REFRESH_LOCK, postRefresh)
      : postRefresh()
    refreshing = run.finally(() => {
      refreshing = null
    })
  }
  return refreshing
}

api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const { config, response } = error
    if (response?.status !== 401 || !config || NO_REFRESH_URLS.includes(config.url)) {
      throw error
    }
    if (config._retried) {
      // 再発行できたのに再送も 401（新しい Cookie が使えない・ユーザーが消えたなど）。ログイン切れとして扱う
      onAuthFailure()
      throw error
    }
    try {
      await refreshOnce()
    } catch {
      onAuthFailure()
      throw error
    }
    config._retried = true
    return api(config)
  },
)
