import { act, render, renderHook, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as authApi from '../api/authApi.js'
import { setAuthFailureHandler } from '../api/client.js'
import { me } from '../test/factories.js'
import AuthProvider from './AuthProvider.jsx'
import { useAuth } from './useAuth.js'

vi.mock('../api/authApi.js', () => ({
  fetchMe: vi.fn(),
  login: vi.fn(),
  signup: vi.fn(),
  logout: vi.fn(),
}))
vi.mock('../api/client.js', () => ({ setAuthFailureHandler: vi.fn() }))

/** ログイン状態と操作をボタンで呼べるようにした表示. */
function Probe() {
  const { user, loading, login, signup, logout, updateUser } = useAuth()
  const run = (fn) => () => fn().catch(() => {})
  return (
    <div>
      <p data-testid="state">{loading ? 'loading' : user ? `${user.handle}:${user.displayName}` : 'guest'}</p>
      <button onClick={run(() => login({ email: 'a', password: 'b' }))}>login</button>
      <button onClick={run(() => signup({ email: 'a' }))}>signup</button>
      <button onClick={run(logout)}>logout</button>
      <button onClick={() => updateUser({ displayName: '新しい名前' })}>update</button>
    </div>
  )
}

const state = () => screen.getByTestId('state').textContent

describe('AuthProvider（ログイン状態. F02）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('起動時に自分の情報を取得し、取得できたらログイン状態にする', async () => {
    authApi.fetchMe.mockResolvedValue(me())

    render(<AuthProvider><Probe /></AuthProvider>)

    expect(state()).toBe('loading')
    await waitFor(() => expect(state()).toBe('me:わたし'))
  })

  it('取得できなければ（401）未ログインのまま確認を終える', async () => {
    authApi.fetchMe.mockRejectedValue(new Error('401'))

    render(<AuthProvider><Probe /></AuthProvider>)

    await waitFor(() => expect(state()).toBe('guest'))
  })

  it('ログイン・登録に成功したら、その応答のユーザーでログイン状態にする', async () => {
    authApi.fetchMe.mockRejectedValue(new Error('401'))
    authApi.login.mockResolvedValue(me({ handle: 'taro', displayName: '太郎' }))
    authApi.signup.mockResolvedValue(me({ handle: 'hana', displayName: '花子' }))
    render(<AuthProvider><Probe /></AuthProvider>)
    await waitFor(() => expect(state()).toBe('guest'))

    await userEvent.click(screen.getByText('login'))
    expect(state()).toBe('taro:太郎')
    expect(authApi.login).toHaveBeenCalledWith({ email: 'a', password: 'b' })

    await userEvent.click(screen.getByText('signup'))
    expect(state()).toBe('hana:花子')
  })

  it('ログアウトに成功したら未ログインにする', async () => {
    authApi.fetchMe.mockResolvedValue(me())
    authApi.logout.mockResolvedValue({})
    render(<AuthProvider><Probe /></AuthProvider>)
    await waitFor(() => expect(state()).toBe('me:わたし'))

    await userEvent.click(screen.getByText('logout'))

    expect(state()).toBe('guest')
  })

  it('ログアウトに失敗したらエラーを投げ、ログイン状態のままにする（サーバーにトークンが残るため）', async () => {
    authApi.fetchMe.mockResolvedValue(me())
    authApi.logout.mockRejectedValue(new Error('network'))
    const { result } = renderHook(() => useAuth(), { wrapper: AuthProvider })
    await waitFor(() => expect(result.current.user).not.toBeNull())

    await expect(act(() => result.current.logout())).rejects.toThrow('network')
    expect(result.current.user.handle).toBe('me')
  })

  it('再発行に失敗した（ログイン切れ）と通知されたら未ログインにする', async () => {
    authApi.fetchMe.mockResolvedValue(me())
    render(<AuthProvider><Probe /></AuthProvider>)
    await waitFor(() => expect(state()).toBe('me:わたし'))

    const onAuthFailure = setAuthFailureHandler.mock.calls[0][0]
    act(() => onAuthFailure())

    expect(state()).toBe('guest')
  })

  it('updateUser は自分の情報の一部だけを書き換える. 未ログインなら何もしない', async () => {
    authApi.fetchMe.mockResolvedValue(me())
    const { result } = renderHook(() => useAuth(), { wrapper: AuthProvider })
    await waitFor(() => expect(result.current.user).not.toBeNull())

    act(() => result.current.updateUser({ displayName: '新しい名前' }))
    expect(result.current.user).toMatchObject({ handle: 'me', displayName: '新しい名前', email: 'me@example.com' })

    act(() => setAuthFailureHandler.mock.calls[0][0]())
    act(() => result.current.updateUser({ displayName: 'x' }))
    expect(result.current.user).toBeNull()
  })

  it('AuthProvider の外で useAuth を使うとエラー', () => {
    vi.spyOn(console, 'error').mockImplementation(() => {})
    expect(() => renderHook(() => useAuth())).toThrow('useAuth は AuthProvider の中で使ってください')
  })
})
