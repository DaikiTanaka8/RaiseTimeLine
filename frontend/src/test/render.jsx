import { render } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router'
import { vi } from 'vitest'
import App from '../App.jsx'
import { AuthContext } from '../auth/AuthContext.js'
import AuthProvider from '../auth/AuthProvider.jsx'
import ToastProvider from '../toast/ToastProvider.jsx'
import { me as meFactory } from './factories.js'

/** 今いる URL を表示する（画面遷移の確認用）. */
function LocationProbe() {
  const location = useLocation()
  return (
    <div data-testid="location" hidden>
      {location.pathname}
      {location.search}
    </div>
  )
}

/** 今の URL（pathname + search）. */
export const currentPath = (screen) => screen.getByTestId('location').textContent

/**
 * コンポーネントをログイン状態・トースト・ルーターの中で表示する.
 *
 * @param options.user ログイン中の自分（AuthContext の user）
 * @param options.route 最初の URL. 配列なら履歴（最後の URL を開いた状態）
 * @param options.path コンポーネントを表示するルート（useParams を使う画面用）. 省略するとすべての URL で表示する
 * @param options.auth AuthContext の値の一部を差し替える（login・logout など）
 * @param options.fakeTimers true なら user-event をフェイクタイマーに合わせる
 */
export function renderWithProviders(
  ui,
  { user = meFactory(), route = '/', path = '*', auth = {}, fakeTimers = false } = {},
) {
  const authValue = {
    user,
    loading: false,
    login: vi.fn(),
    signup: vi.fn(),
    logout: vi.fn(),
    updateUser: vi.fn(),
    ...auth,
  }
  const events = userEvent.setup(fakeTimers ? { advanceTimers: vi.advanceTimersByTime } : {})
  const result = render(
    <MemoryRouter initialEntries={Array.isArray(route) ? route : [route]}>
      <AuthContext.Provider value={authValue}>
        <ToastProvider>
          <Routes>
            <Route path={path} element={ui} />
            {path !== '*' && <Route path="*" element={null} />}
          </Routes>
          <LocationProbe />
        </ToastProvider>
      </AuthContext.Provider>
    </MemoryRouter>,
  )
  return { ...result, user: events, auth: authValue }
}

/**
 * アプリ全体（ルーティング・本物の AuthProvider・ToastProvider）を表示する. 画面のテスト用.
 * ログイン状態は GET /api/auth/me の応答（MSW）で決まる.
 */
export function renderApp(route = '/', { fakeTimers = false } = {}) {
  const events = userEvent.setup(fakeTimers ? { advanceTimers: vi.advanceTimersByTime } : {})
  const result = render(
    <MemoryRouter initialEntries={[route]}>
      <AuthProvider>
        <ToastProvider>
          <App />
          <LocationProbe />
        </ToastProvider>
      </AuthProvider>
    </MemoryRouter>,
  )
  return { ...result, user: events }
}
