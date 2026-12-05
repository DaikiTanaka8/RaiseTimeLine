import { screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it } from 'vitest'
import { me, page } from '../test/factories.js'
import { currentPath, renderApp } from '../test/render.jsx'
import { guest, loginAs } from '../test/session.js'
import { errorResponse, http, HttpResponse, recorder, server } from '../test/server.js'

/** ログイン後に開くホームのタイムライン（中身は問わない）. */
const emptyHome = () =>
  server.use(http.get('/api/posts', () => HttpResponse.json(page([], null, { newestCursor: null }))))

describe('画面遷移とログイン状態（ルートガード）', () => {
  it('未ログインでホームを開くとログイン画面（S01）へ移る', async () => {
    guest()

    renderApp('/')

    expect(await screen.findByRole('heading', { name: 'ログイン' })).toBeInTheDocument()
    expect(currentPath(screen)).toBe('/login')
  })

  it.each(['/login', '/signup'])('ログイン済みで %s を開くとホーム（S03）へ移る', async (route) => {
    loginAs()
    emptyHome()

    renderApp(route)

    expect(await screen.findByRole('heading', { name: 'ホーム' })).toBeInTheDocument()
    expect(currentPath(screen)).toBe('/')
  })

  it('存在しない URL はログインしていなくても 404（S09）を表示する', async () => {
    guest()

    renderApp('/no/such/page')

    expect(await screen.findByRole('heading', { name: 'ページが見つかりません' })).toBeInTheDocument()
    expect(screen.getByText('404')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'ホームへ戻る' })).toHaveAttribute('href', '/')
  })
})

describe('S01 ログイン（F02）', () => {
  let log

  beforeEach(() => {
    guest()
    log = recorder()
  })

  const fill = async (user, email, password) => {
    await user.type(await screen.findByLabelText('メールアドレス'), email)
    await user.type(screen.getByLabelText('パスワード'), password)
  }

  it('ログインに成功するとホームへ移り、ナビに自分の表示名を出す', async () => {
    server.use(
      http.post('/api/auth/login', async ({ request }) => {
        await log.record(request)
        return HttpResponse.json(me({ displayName: '太郎' }))
      }),
    )
    emptyHome()
    const { user } = renderApp('/login')
    await fill(user, 'taro@example.com', 'password1')

    await user.click(screen.getByRole('button', { name: 'ログイン' }))

    expect(await screen.findByRole('heading', { name: 'ホーム' })).toBeInTheDocument()
    expect(currentPath(screen)).toBe('/')
    expect(screen.getByText('太郎')).toBeInTheDocument()
    expect(log.requests[0].body).toEqual({ email: 'taro@example.com', password: 'password1' })
  })

  it('メールアドレスかパスワードが違えば（401）どちらが違うかは言わずにメッセージを出す', async () => {
    server.use(
      http.post('/api/auth/login', () =>
        errorResponse(401, 'INVALID_CREDENTIALS', 'メールアドレスまたはパスワードが違います'),
      ),
    )
    const { user } = renderApp('/login')
    await fill(user, 'taro@example.com', 'wrong')

    await user.click(screen.getByRole('button', { name: 'ログイン' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('メールアドレスまたはパスワードが違います')
    expect(screen.getByRole('button', { name: 'ログイン' })).toBeEnabled()
    expect(currentPath(screen)).toBe('/login')
  })

  it('入力が空なら（400）項目ごとにメッセージを出す', async () => {
    server.use(
      http.post('/api/auth/login', () =>
        errorResponse(400, 'VALIDATION_ERROR', '入力内容を確認してください', [
          { field: 'email', message: 'メールアドレスを入力してください' },
          { field: 'password', message: 'パスワードを入力してください' },
        ]),
      ),
    )
    const { user } = renderApp('/login')
    await screen.findByLabelText('メールアドレス')

    await user.click(screen.getByRole('button', { name: 'ログイン' }))

    expect(await screen.findByText('メールアドレスを入力してください')).toBeInTheDocument()
    expect(screen.getByText('パスワードを入力してください')).toBeInTheDocument()
    expect(screen.getByLabelText('メールアドレス')).toHaveAttribute('aria-invalid', 'true')
  })

  it('通信に失敗したら通信エラーのメッセージ', async () => {
    server.use(http.post('/api/auth/login', () => HttpResponse.error()))
    const { user } = renderApp('/login')
    await fill(user, 'taro@example.com', 'password1')

    await user.click(screen.getByRole('button', { name: 'ログイン' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('通信に失敗しました')
  })

  it('送信中は「ログイン中…」で押せない', async () => {
    let release
    server.use(
      http.post('/api/auth/login', async () => {
        await new Promise((r) => (release = r))
        return errorResponse(401, 'INVALID_CREDENTIALS', 'x')
      }),
    )
    const { user } = renderApp('/login')
    await fill(user, 'taro@example.com', 'password1')

    await user.click(screen.getByRole('button', { name: 'ログイン' }))

    expect(screen.getByRole('button', { name: 'ログイン中…' })).toBeDisabled()
    await waitFor(() => expect(release).toBeTypeOf('function'))
    release()
  })

  it('新規登録へのリンクがある', async () => {
    const { user } = renderApp('/login')

    await user.click(await screen.findByRole('link', { name: '新規登録' }))

    expect(await screen.findByRole('heading', { name: 'アカウントを作成' })).toBeInTheDocument()
  })
})

describe('S02 新規登録（F01）', () => {
  let log

  beforeEach(() => {
    guest()
    log = recorder()
    server.use(
      http.post('/api/auth/signup', async ({ request }) => {
        await log.record(request)
        return HttpResponse.json(me({ handle: 'taro', displayName: '太郎' }), { status: 201 })
      }),
    )
  })

  const fill = async (user, values) => {
    await screen.findByLabelText('メールアドレス')
    const labels = { email: 'メールアドレス', password: 'パスワード', handle: 'ID（handle）', displayName: '表示名' }
    for (const [key, value] of Object.entries(values)) {
      if (value) await user.type(screen.getByLabelText(labels[key]), value)
    }
  }

  it('メールアドレスは他のユーザーに公開されないことを示す', async () => {
    renderApp('/signup')

    expect(await screen.findByLabelText('メールアドレス')).toHaveAccessibleDescription('ほかのユーザーには公開されません')
  })

  it('送信前に形式を確かめ、エラーがあれば送信しない', async () => {
    const { user } = renderApp('/signup')
    await fill(user, { email: 'taro', password: 'short', handle: 'ab', displayName: '' })

    await user.click(screen.getByRole('button', { name: '登録する' }))

    expect(screen.getByText('メールアドレスの形式が正しくありません')).toBeInTheDocument()
    expect(screen.getByText(/^パスワードは8〜72文字/)).toBeInTheDocument()
    expect(screen.getByText('IDは3〜15文字の半角英数字と_で入力してください')).toBeInTheDocument()
    expect(screen.getByText('表示名を入力してください')).toBeInTheDocument()
    expect(log.requests).toHaveLength(0)
  })

  it('登録に成功するとそのままログイン状態でホームへ移る', async () => {
    emptyHome()
    const { user } = renderApp('/signup')
    await fill(user, { email: 'taro@example.com', password: 'password1', handle: 'taro', displayName: '太郎' })

    await user.click(screen.getByRole('button', { name: '登録する' }))

    expect(await screen.findByRole('heading', { name: 'ホーム' })).toBeInTheDocument()
    expect(log.requests[0].body).toEqual({
      email: 'taro@example.com',
      password: 'password1',
      handle: 'taro',
      displayName: '太郎',
    })
  })

  it('メールアドレスと ID が使われていたら（409）それぞれの項目にメッセージを出す', async () => {
    server.use(
      http.post('/api/auth/signup', () =>
        errorResponse(409, 'DUPLICATE', 'メールアドレスとIDは既に使われています', [
          { field: 'email', message: 'このメールアドレスは既に登録されています' },
          { field: 'handle', message: 'このIDは既に使われています' },
        ]),
      ),
    )
    const { user } = renderApp('/signup')
    await fill(user, { email: 'taro@example.com', password: 'password1', handle: 'taro', displayName: '太郎' })

    await user.click(screen.getByRole('button', { name: '登録する' }))

    expect(await screen.findByText('このメールアドレスは既に登録されています')).toBeInTheDocument()
    expect(screen.getByText('このIDは既に使われています')).toBeInTheDocument()
    expect(screen.getByLabelText('ID（handle）')).toHaveAttribute('aria-invalid', 'true')
    expect(screen.getByRole('button', { name: '登録する' })).toBeEnabled()
  })

  it('予約語の ID（400）はサーバーのメッセージを ID の欄に出す', async () => {
    server.use(
      http.post('/api/auth/signup', () =>
        errorResponse(400, 'VALIDATION_ERROR', '入力内容を確認してください', [
          { field: 'handle', message: 'このIDは使用できません' },
        ]),
      ),
    )
    const { user } = renderApp('/signup')
    await fill(user, { email: 'taro@example.com', password: 'password1', handle: 'search', displayName: '太郎' })

    await user.click(screen.getByRole('button', { name: '登録する' }))

    expect(await screen.findByText('このIDは使用できません')).toBeInTheDocument()
  })

  it('ログイン画面へのリンクがある', async () => {
    const { user } = renderApp('/signup')

    await user.click(await screen.findByRole('link', { name: 'ログイン' }))

    expect(currentPath(screen)).toBe('/login')
  })
})
