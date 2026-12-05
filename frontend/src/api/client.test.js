import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { errorResponse, http, HttpResponse, recorder, server } from '../test/server.js'
import { api, setAuthFailureHandler } from './client.js'

/**
 * 401 のときの自動再発行（F02）. 状態遷移:
 *   リクエスト → 401 → 再発行（POST /auth/refresh） → 成功なら 1 回だけ送り直す
 *                                                   → 失敗ならログイン切れ（onAuthFailure）
 */
describe('api（axios）の 401 自動再発行', () => {
  let onAuthFailure
  let refresh

  beforeEach(() => {
    onAuthFailure = vi.fn()
    setAuthFailureHandler(onAuthFailure)
    refresh = recorder()
  })

  /** 再発行 API. 成功なら 204. */
  const refreshHandler = (status = 204) =>
    http.post('/api/auth/refresh', async ({ request }) => {
      await refresh.record(request)
      return status === 204 ? new HttpResponse(null, { status }) : errorResponse(status, 'UNAUTHORIZED')
    })

  /** 最初の count 回は 401、その後は 200 を返す API. */
  const failingThenOk = (path, count = 1) => {
    let calls = 0
    const handler = http.get(path, () => {
      calls += 1
      return calls <= count
        ? errorResponse(401, 'UNAUTHORIZED', 'ログインしてください')
        : HttpResponse.json({ ok: true, calls })
    })
    return { handler, calls: () => calls }
  }

  it('401 なら再発行してから元のリクエストを 1 回だけ送り直す', async () => {
    const me = failingThenOk('/api/auth/me')
    server.use(me.handler, refreshHandler())

    const response = await api.get('/auth/me')

    expect(response.data).toEqual({ ok: true, calls: 2 })
    expect(refresh.requests).toHaveLength(1)
    // サーバーは JSON 限定（強制ログアウト対策）なので、空のボディ {} を JSON で送る
    expect(refresh.requests[0].body).toEqual({})
    expect(refresh.requests[0].headers.get('content-type')).toContain('application/json')
    expect(onAuthFailure).not.toHaveBeenCalled()
  })

  it('同時に複数の 401 が来ても再発行は 1 回だけ（同じリフレッシュトークンは 1 回しか使えない）', async () => {
    const a = failingThenOk('/api/posts')
    const b = failingThenOk('/api/users/search')
    server.use(a.handler, b.handler, refreshHandler())

    const [ra, rb] = await Promise.all([api.get('/posts'), api.get('/users/search')])

    expect(ra.status).toBe(200)
    expect(rb.status).toBe(200)
    expect(refresh.requests).toHaveLength(1)
  })

  it('再発行に失敗したらログイン切れとして扱い、元のエラーを返す', async () => {
    server.use(failingThenOk('/api/auth/me', 99).handler, refreshHandler(401))

    await expect(api.get('/auth/me')).rejects.toMatchObject({ response: { status: 401 } })
    expect(onAuthFailure).toHaveBeenCalledTimes(1)
  })

  it('送り直しても 401 ならログイン切れとして扱い、それ以上は送り直さない（無限ループしない）', async () => {
    const me = failingThenOk('/api/auth/me', 99)
    server.use(me.handler, refreshHandler())

    await expect(api.get('/auth/me')).rejects.toMatchObject({ response: { status: 401 } })
    expect(me.calls()).toBe(2)
    expect(refresh.requests).toHaveLength(1)
    expect(onAuthFailure).toHaveBeenCalledTimes(1)
  })

  it.each(['/auth/login', '/auth/signup', '/auth/logout'])(
    '%s の 401 は再発行しない（ログイン操作そのもの）',
    async (path) => {
      server.use(
        http.post(`/api${path}`, () => errorResponse(401, 'INVALID_CREDENTIALS')),
        refreshHandler(),
      )

      await expect(api.post(path, {})).rejects.toMatchObject({ response: { status: 401 } })
      expect(refresh.requests).toHaveLength(0)
      expect(onAuthFailure).not.toHaveBeenCalled()
    },
  )

  it('再発行そのものの 401 では再発行を繰り返さない', async () => {
    server.use(refreshHandler(401))

    await expect(api.post('/auth/refresh', {})).rejects.toMatchObject({ response: { status: 401 } })
    expect(refresh.requests).toHaveLength(1)
  })

  it.each([400, 403, 404, 500])('%i は再発行せずにそのまま返す', async (status) => {
    server.use(http.get('/api/posts/1', () => errorResponse(status, 'X')), refreshHandler())

    await expect(api.get('/posts/1')).rejects.toMatchObject({ response: { status } })
    expect(refresh.requests).toHaveLength(0)
  })

  it('通信に失敗した（応答がない）ときも再発行しない', async () => {
    server.use(http.get('/api/posts', () => HttpResponse.error()), refreshHandler())

    await expect(api.get('/posts')).rejects.toThrow()
    expect(refresh.requests).toHaveLength(0)
  })

  describe('Web Locks API があるブラウザ', () => {
    let request

    beforeEach(() => {
      request = vi.fn((name, callback) => callback())
      Object.defineProperty(navigator, 'locks', { value: { request }, configurable: true })
    })

    afterEach(() => {
      delete navigator.locks
    })

    it('タブをまたいで順番に再発行するため、ロックを取ってから再発行する', async () => {
      server.use(failingThenOk('/api/auth/me').handler, refreshHandler())

      await api.get('/auth/me')

      expect(request).toHaveBeenCalledWith('raisetimeline-refresh', expect.any(Function))
      expect(refresh.requests).toHaveLength(1)
    })
  })
})
