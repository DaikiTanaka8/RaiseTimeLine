import { screen, waitFor, within } from '@testing-library/react'
import { beforeEach, describe, expect, it } from 'vitest'
import { comment as commentFactory, page, post as postFactory } from '../test/factories.js'
import { currentPath, renderApp } from '../test/render.jsx'
import { loginAs } from '../test/session.js'
import { errorResponse, http, HttpResponse, server } from '../test/server.js'

const commentBodies = () =>
  [...document.querySelectorAll('.comment-card .post-body')].map((el) => el.textContent)
const commentCount = () => screen.getByLabelText(/^コメント \d+件$/)

const comments = (count, from = 1) =>
  Array.from({ length: count }, (_, i) => commentFactory({ id: from + i, body: `コメント${from + i}` }))

/** S04 投稿詳細（F08・F09・F10）. */
describe('PostDetailPage', () => {
  beforeEach(() => {
    loginAs()
  })

  /** 投稿 1 とコメント一覧の API. */
  const detail = (post, commentPages) =>
    server.use(
      http.get('/api/posts/1', () => (post instanceof Response ? post : HttpResponse.json(post))),
      http.get('/api/posts/1/comments', ({ request }) => {
        const cursor = new URL(request.url).searchParams.get('cursor') ?? ''
        const result = commentPages[cursor]
        return result instanceof Response ? result : HttpResponse.json(result)
      }),
    )

  it('投稿（秒まで）とコメントを古い順に表示する', async () => {
    detail(postFactory({ commentCount: 2 }), { '': page(comments(2), null) })

    renderApp('/posts/1')

    expect(await screen.findByText('2026/11/01 12:00:00')).toBeInTheDocument()
    expect(commentBodies()).toEqual(['コメント1', 'コメント2'])
    expect(commentCount()).toHaveTextContent('2')
  })

  it('コメントがなければ最初のコメントを促す', async () => {
    detail(postFactory(), { '': page([], null) })

    renderApp('/posts/1')

    expect(await screen.findByText('まだコメントはありません。最初のコメントを書いてみましょう')).toBeInTheDocument()
  })

  it('投稿が見つからなければ（404）404 を表示する', async () => {
    detail(errorResponse(404, 'NOT_FOUND'), { '': page([], null) })

    renderApp('/posts/1')

    expect(await screen.findByRole('heading', { name: 'ページが見つかりません' })).toBeInTheDocument()
  })

  it('読み込みに失敗したら「再試行」で読み直せる', async () => {
    let fail = true
    server.use(
      http.get('/api/posts/1', () => (fail ? errorResponse(500, 'X') : HttpResponse.json(postFactory()))),
      http.get('/api/posts/1/comments', () => HttpResponse.json(page([], null))),
    )
    const { user } = renderApp('/posts/1')
    await screen.findByText('読み込めませんでした')

    fail = false
    await user.click(screen.getByRole('button', { name: '再試行' }))

    expect(await screen.findByText('2026/11/01 12:00:00')).toBeInTheDocument()
  })

  it('コメントが 20 件より多ければ「さらに読み込む」で続きを読み込む', async () => {
    detail(postFactory({ commentCount: 22 }), {
      '': page(comments(20), 'c1'),
      c1: page(comments(2, 21), null),
    })
    const { user } = renderApp('/posts/1')
    await waitFor(() => expect(commentBodies()).toHaveLength(20))

    await user.click(screen.getByRole('button', { name: 'さらに読み込む' }))

    await waitFor(() => expect(commentBodies()).toHaveLength(22))
    expect(screen.queryByRole('button', { name: 'さらに読み込む' })).not.toBeInTheDocument()
  })

  it('続きの読み込みに失敗したら「再試行」にする', async () => {
    detail(postFactory(), { '': page(comments(20), 'c1'), c1: errorResponse(500, 'X') })
    const { user } = renderApp('/posts/1')
    await waitFor(() => expect(commentBodies()).toHaveLength(20))

    await user.click(screen.getByRole('button', { name: 'さらに読み込む' }))

    expect(await screen.findByRole('button', { name: '再試行' })).toBeInTheDocument()
    expect(screen.getByRole('alert')).toHaveTextContent('読み込めませんでした')
  })

  it('コメントすると末尾に追加し、コメント数を 1 増やす', async () => {
    detail(postFactory({ commentCount: 1 }), { '': page(comments(1), null) })
    server.use(
      http.post('/api/posts/1/comments', () =>
        HttpResponse.json(commentFactory({ id: 9, body: '新しいコメント' }), { status: 201 }),
      ),
    )
    const { user } = renderApp('/posts/1')
    await waitFor(() => expect(commentBodies()).toHaveLength(1))

    await user.type(screen.getByRole('textbox', { name: 'コメント' }), '新しいコメント')
    await user.click(screen.getByRole('button', { name: 'コメントする' }))

    await waitFor(() => expect(commentBodies()).toEqual(['コメント1', '新しいコメント']))
    expect(commentCount()).toHaveTextContent('2')
    expect(screen.getByRole('status')).toHaveTextContent('コメントしました')
  })

  it('続きを読み込んでいないときは、コメントしても一覧には足さず件数だけ増やす（古い順のため）', async () => {
    detail(postFactory({ commentCount: 21 }), { '': page(comments(20), 'c1') })
    server.use(
      http.post('/api/posts/1/comments', () => HttpResponse.json(commentFactory({ id: 99 }), { status: 201 })),
    )
    const { user } = renderApp('/posts/1')
    await waitFor(() => expect(commentBodies()).toHaveLength(20))

    await user.type(screen.getByRole('textbox', { name: 'コメント' }), 'あ')
    await user.click(screen.getByRole('button', { name: 'コメントする' }))

    await waitFor(() => expect(commentCount()).toHaveTextContent('22'))
    expect(commentBodies()).toHaveLength(20)
  })

  it('自分のコメントを削除すると一覧から除き、コメント数を 1 減らす（0 未満にはしない）', async () => {
    detail(postFactory({ commentCount: 0 }), {
      '': page([commentFactory({ id: 5, body: '消すコメント', author: { handle: 'me', displayName: 'わたし' } })], null),
    })
    server.use(http.delete('/api/comments/5', () => new HttpResponse(null, { status: 204 })))
    const { user } = renderApp('/posts/1')
    const card = (await screen.findByText('消すコメント')).closest('article')

    await user.click(within(card).getByRole('button', { name: 'メニュー' }))
    await user.click(screen.getByRole('menuitem', { name: '削除' }))
    await user.click(screen.getByRole('button', { name: '削除する' }))

    await waitFor(() => expect(commentBodies()).toEqual([]))
    expect(commentCount()).toHaveTextContent('0')
  })

  it('コメントしようとした投稿が削除されていたら 404 を表示する', async () => {
    detail(postFactory(), { '': page([], null) })
    server.use(http.post('/api/posts/1/comments', () => errorResponse(404, 'NOT_FOUND')))
    const { user } = renderApp('/posts/1')
    await screen.findByRole('textbox', { name: 'コメント' })

    await user.type(screen.getByRole('textbox', { name: 'コメント' }), 'あ')
    await user.click(screen.getByRole('button', { name: 'コメントする' }))

    expect(await screen.findByRole('heading', { name: 'ページが見つかりません' })).toBeInTheDocument()
    expect(screen.getByRole('alert')).toHaveTextContent('投稿が見つかりません')
  })

  it('自分の投稿を削除するとホームへ戻る', async () => {
    detail(postFactory({ author: { handle: 'me', displayName: 'わたし' } }), { '': page([], null) })
    server.use(
      http.delete('/api/posts/1', () => new HttpResponse(null, { status: 204 })),
      http.get('/api/posts', () => HttpResponse.json(page([], null))),
    )
    const { user } = renderApp('/posts/1')
    await screen.findByText('2026/11/01 12:00:00')

    await user.click(screen.getByRole('button', { name: 'メニュー' }))
    await user.click(screen.getByRole('menuitem', { name: '削除' }))
    await user.click(screen.getByRole('button', { name: '削除する' }))

    await waitFor(() => expect(currentPath(screen)).toBe('/'))
  })

  it('URL を直接開いたときの「戻る」はホームへ移る', async () => {
    detail(postFactory(), { '': page([], null) })
    server.use(http.get('/api/posts', () => HttpResponse.json(page([], null))))
    const { user } = renderApp('/posts/1')
    await screen.findByText('2026/11/01 12:00:00')

    await user.click(screen.getByRole('button', { name: '戻る' }))

    expect(currentPath(screen)).toBe('/')
  })
})
