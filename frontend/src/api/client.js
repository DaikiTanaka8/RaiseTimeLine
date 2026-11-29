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

/** 再発行に失敗した（＝ログイン切れ）ときに呼ぶ処理. AuthProvider が設定する. */
let onAuthFailure = () => {}

export function setAuthFailureHandler(handler) {
  onAuthFailure = handler
}

function refreshOnce() {
  if (!refreshing) {
    // サーバーは JSON 限定（強制ログアウト対策）なので、空のボディ {} を JSON で送る
    refreshing = api.post('/auth/refresh', {}).finally(() => {
      refreshing = null
    })
  }
  return refreshing
}

api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const { config, response } = error
    if (
      response?.status !== 401 ||
      !config ||
      config._retried ||
      NO_REFRESH_URLS.includes(config.url)
    ) {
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
