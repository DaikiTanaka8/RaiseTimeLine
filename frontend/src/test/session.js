import { me } from './factories.js'
import { errorResponse, http, HttpResponse, server } from './server.js'

/** ログイン済みの状態にする（GET /api/auth/me が自分の情報を返す）. */
export function loginAs(user = me()) {
  server.use(http.get('/api/auth/me', () => HttpResponse.json(user)))
  return user
}

/** 未ログインの状態にする（/auth/me も再発行も 401）. */
export function guest() {
  server.use(
    http.get('/api/auth/me', () => errorResponse(401, 'UNAUTHORIZED', 'ログインしてください')),
    http.post('/api/auth/refresh', () => errorResponse(401, 'UNAUTHORIZED', 'ログインしてください')),
  )
}
