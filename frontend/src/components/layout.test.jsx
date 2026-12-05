import { render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { AuthContext } from '../auth/AuthContext.js'
import { me } from '../test/factories.js'
import { renderWithProviders } from '../test/render.jsx'
import AppLayout from './AppLayout.jsx'
import GuestOnly from './GuestOnly.jsx'
import RequireAuth from './RequireAuth.jsx'

/**
 * ルートガード（デシジョンテーブル）:
 * | ログイン確認中 | ログイン | RequireAuth（ログイン後の画面） | GuestOnly（S01・S02） |
 * |----------------|----------|-------------------------------|-----------------------|
 * | はい           | -        | 読み込み中                    | 読み込み中            |
 * | いいえ         | いいえ   | S01 ログインへ                | 画面を表示            |
 * | いいえ         | はい     | 画面を表示                    | S03 ホームへ          |
 */
describe('RequireAuth・GuestOnly（ルートガード）', () => {
  const renderGuards = (route, { user, loading }) =>
    render(
      <MemoryRouter initialEntries={[route]}>
        <AuthContext.Provider value={{ user, loading }}>
          <Routes>
            <Route element={<GuestOnly />}>
              <Route path="/login" element={<p>ログイン画面</p>} />
            </Route>
            <Route element={<RequireAuth />}>
              <Route path="/" element={<p>ホーム画面</p>} />
            </Route>
          </Routes>
        </AuthContext.Provider>
      </MemoryRouter>,
    )

  it.each(['/', '/login'])('ログイン確認中は %s でも読み込み中を表示する', (route) => {
    renderGuards(route, { user: null, loading: true })

    expect(screen.getByRole('status')).toHaveTextContent('読み込み中…')
  })

  it('未ログインでログイン後の画面を開くとログイン画面へ移る', () => {
    renderGuards('/', { user: null, loading: false })

    expect(screen.getByText('ログイン画面')).toBeInTheDocument()
  })

  it('未ログインならログイン画面を表示する', () => {
    renderGuards('/login', { user: null, loading: false })

    expect(screen.getByText('ログイン画面')).toBeInTheDocument()
  })

  it('ログイン済みならログイン後の画面を表示する', () => {
    renderGuards('/', { user: me(), loading: false })

    expect(screen.getByText('ホーム画面')).toBeInTheDocument()
  })

  it('ログイン済みでログイン画面を開くとホームへ移る', () => {
    renderGuards('/login', { user: me(), loading: false })

    expect(screen.getByText('ホーム画面')).toBeInTheDocument()
  })
})

describe('AppLayout（ログイン後の共通レイアウト）', () => {
  it('ナビゲーションと自分の表示名・@handle を表示する', () => {
    renderWithProviders(<AppLayout />)

    expect(screen.getByRole('link', { name: 'ホーム' })).toHaveAttribute('href', '/')
    expect(screen.getByRole('link', { name: 'ユーザーを探す' })).toHaveAttribute('href', '/search')
    expect(screen.getByRole('link', { name: 'プロフィール' })).toHaveAttribute('href', '/users/me')
    expect(screen.getByText('わたし')).toBeInTheDocument()
    expect(screen.getByText('@me')).toBeInTheDocument()
  })

  it.each([
    ['/', 'ホーム'],
    ['/search', 'ユーザーを探す'],
    ['/users/me', 'プロフィール'],
    ['/settings/profile', 'プロフィール'],
  ])('%s を開いているときは「%s」を選択中にする', (route, name) => {
    renderWithProviders(<AppLayout />, { route })

    expect(screen.getByRole('link', { name })).toHaveClass('active')
  })

  it('他人のプロフィールではナビのプロフィールを選択中にしない', () => {
    renderWithProviders(<AppLayout />, { route: '/users/bob' })

    expect(screen.getByRole('link', { name: 'プロフィール' })).not.toHaveClass('active')
  })

  it('ログアウトを押すと logout を呼び、終わるまで「ログアウト中…」で押せない', async () => {
    let resolve
    const logout = vi.fn(() => new Promise((r) => (resolve = r)))
    const { user } = renderWithProviders(<AppLayout />, { auth: { logout } })

    await user.click(screen.getByRole('button', { name: 'ログアウト' }))

    expect(logout).toHaveBeenCalledTimes(1)
    expect(screen.getByRole('button', { name: 'ログアウト' })).toHaveTextContent('ログアウト中…')
    expect(screen.getByRole('button', { name: 'ログアウト' })).toBeDisabled()
    resolve()
  })

  it('ログアウトに失敗したらメッセージを出し、もう一度押せるようにする', async () => {
    const logout = vi.fn().mockRejectedValue(new Error('network'))
    const { user } = renderWithProviders(<AppLayout />, { auth: { logout } })

    await user.click(screen.getByRole('button', { name: 'ログアウト' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('ログアウトに失敗しました')
    await waitFor(() => expect(screen.getByRole('button', { name: 'ログアウト' })).toBeEnabled())
  })
})
