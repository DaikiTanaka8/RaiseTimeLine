import { act, renderHook, waitFor } from '@testing-library/react'
import { CanceledError } from 'axios'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fetchUser } from '../api/userApi.js'
import { user } from '../test/factories.js'
import { useUser } from './useUser.js'

vi.mock('../api/userApi.js', () => ({ fetchUser: vi.fn() }))

const httpError = (status) => Object.assign(new Error(String(status)), { response: { status } })

/** useUser（プロフィール・フォロー一覧のヘッダー）. 応答ごとの状態: 200 → ready / 404 → notFound / 401 → そのまま / その他 → error. */
describe('useUser', () => {
  beforeEach(() => {
    fetchUser.mockReset()
  })

  it('取得できたら ready', async () => {
    fetchUser.mockResolvedValue(user({ handle: 'bob' }))

    const { result } = renderHook(() => useUser('bob'))

    expect(result.current.status).toBe('loading')
    await waitFor(() => expect(result.current.status).toBe('ready'))
    expect(result.current.user.handle).toBe('bob')
    expect(fetchUser).toHaveBeenCalledWith('bob', expect.any(AbortSignal))
  })

  it.each([
    [404, 'notFound'],
    [500, 'error'],
    [undefined, 'error'],
  ])('%s なら %s', async (status, expected) => {
    fetchUser.mockRejectedValue(status ? httpError(status) : new Error('network'))

    const { result } = renderHook(() => useUser('bob'))

    await waitFor(() => expect(result.current.status).toBe(expected))
  })

  it('401（ログイン切れ）なら状態を変えない（ログイン画面へ移るため）', async () => {
    fetchUser.mockRejectedValue(httpError(401))

    const { result } = renderHook(() => useUser('bob'))

    await waitFor(() => expect(fetchUser).toHaveBeenCalled())
    await act(async () => {})
    expect(result.current.status).toBe('loading')
  })

  it('中断（画面を離れた）は無視する', async () => {
    fetchUser.mockRejectedValue(new CanceledError())

    const { result } = renderHook(() => useUser('bob'))

    await act(async () => {})
    expect(result.current.status).toBe('loading')
  })

  it('retry で取り直す', async () => {
    fetchUser.mockRejectedValueOnce(httpError(500)).mockResolvedValueOnce(user())
    const { result } = renderHook(() => useUser('alice'))
    await waitFor(() => expect(result.current.status).toBe('error'))

    act(() => result.current.retry())

    expect(result.current.status).toBe('loading')
    await waitFor(() => expect(result.current.status).toBe('ready'))
    expect(fetchUser).toHaveBeenCalledTimes(2)
  })

  it('setUser でフォロー操作の結果を反映できる', async () => {
    fetchUser.mockResolvedValue(user({ followerCount: 1 }))
    const { result } = renderHook(() => useUser('alice'))
    await waitFor(() => expect(result.current.status).toBe('ready'))

    act(() => result.current.setUser((u) => ({ ...u, followerCount: 2 })))

    expect(result.current.user.followerCount).toBe(2)
  })

  it('画面を離れたらリクエストを中断する', () => {
    fetchUser.mockReturnValue(new Promise(() => {}))
    const { unmount } = renderHook(() => useUser('alice'))

    unmount()

    expect(fetchUser.mock.calls[0][1].aborted).toBe(true)
  })
})
