import { act, screen, waitFor } from '@testing-library/react'
import { createRef } from 'react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { page, post as postFactory, posts } from '../test/factories.js'
import { triggerIntersection } from '../test/intersection.js'
import { renderWithProviders } from '../test/render.jsx'
import { errorResponse, http, HttpResponse, recorder, server } from '../test/server.js'
import Timeline from './Timeline.jsx'
import UserPostList from './UserPostList.jsx'

const bodies = () => [...document.querySelectorAll('.post-body')].map((el) => el.textContent)

/** タイムライン（F07）. 20 件ずつ・無限スクロール・新着バナー・自分の投稿を先頭に追加. */
describe('Timeline', () => {
  let log

  beforeEach(() => {
    log = recorder()
  })

  /** タイムライン API. cursor ごとに返すページを決める. */
  const timeline = (byCursor) =>
    server.use(
      http.get('/api/posts', async ({ request }) => {
        await log.record(request)
        const cursor = new URL(request.url).searchParams.get('cursor') ?? ''
        const result = byCursor[cursor]
        return typeof result === 'function' ? result() : HttpResponse.json(result)
      }),
    )

  it('選んだタブの投稿を新しい順に表示する', async () => {
    timeline({ '': page(posts(2), null, { newestCursor: 'n1' }) })

    renderWithProviders(<Timeline tab="following" onReload={() => {}} />)

    await waitFor(() => expect(bodies()).toEqual(['投稿1', '投稿2']))
    expect(log.requests[0].url.searchParams.get('tab')).toBe('following')
  })

  it('末尾の目印が見えたら続きを読み込み、すべて読んだら「これ以上はありません」', async () => {
    timeline({
      '': page(posts(20), 'c1', { newestCursor: 'n1' }),
      c1: page(posts(5, 21), null),
    })
    renderWithProviders(<Timeline tab="all" onReload={() => {}} />)
    await waitFor(() => expect(bodies()).toHaveLength(20))

    act(() => triggerIntersection())

    await waitFor(() => expect(bodies()).toHaveLength(25))
    expect(log.requests[1].url.searchParams.get('cursor')).toBe('c1')
    expect(screen.getByText('これ以上はありません')).toBeInTheDocument()
  })

  it.each([
    ['all', 'まだ投稿がありません', false],
    ['following', 'ユーザーを探してフォローしてみましょう', true],
  ])('%s タブで投稿が 0 件なら「%s」', async (tab, message, searchLink) => {
    timeline({ '': page([], null, { newestCursor: null }) })

    renderWithProviders(<Timeline tab={tab} onReload={() => {}} />)

    expect(await screen.findByText(message)).toBeInTheDocument()
    expect(!!screen.queryByRole('link', { name: 'ユーザーを探す' })).toBe(searchLink)
  })

  it('読み込みに失敗したら「再試行」で読み直せる', async () => {
    let fail = true
    timeline({
      '': () => (fail ? errorResponse(500, 'X') : HttpResponse.json(page(posts(1), null))),
    })
    const { user } = renderWithProviders(<Timeline tab="all" onReload={() => {}} />)
    await screen.findByRole('alert')

    fail = false
    await user.click(screen.getByRole('button', { name: '再試行' }))

    await waitFor(() => expect(bodies()).toEqual(['投稿1']))
  })

  it('prepend で自分の投稿を先頭に追加し、同じ投稿は重複させない', async () => {
    timeline({ '': page(posts(2), null) })
    const ref = createRef()
    renderWithProviders(<Timeline ref={ref} tab="all" onReload={() => {}} />)
    await waitFor(() => expect(bodies()).toHaveLength(2))

    act(() => ref.current.prepend(postFactory({ id: 99, body: '新しい投稿' })))
    act(() => ref.current.prepend(postFactory({ id: 99, body: '新しい投稿' })))

    expect(bodies()).toEqual(['新しい投稿', '投稿1', '投稿2'])
  })

  it('いいねの結果を一覧の投稿に反映し、削除済みの投稿（404）は一覧から除いて知らせる', async () => {
    timeline({ '': page(posts(2), null) })
    server.use(
      http.post('/api/posts/1/like', () => HttpResponse.json({ likeCount: 9, likedByMe: true })),
      http.post('/api/posts/2/like', () => errorResponse(404, 'NOT_FOUND')),
    )
    const { user } = renderWithProviders(<Timeline tab="all" onReload={() => {}} />)
    await waitFor(() => expect(bodies()).toHaveLength(2))

    const [first, second] = screen.getAllByRole('button', { name: /いいね/ })
    await user.click(first)
    await waitFor(() => expect(first).toHaveAccessibleName('いいね 9件'))

    await user.click(second)
    expect(await screen.findByRole('alert')).toHaveTextContent('投稿が見つかりません')
    expect(bodies()).toEqual(['投稿1'])
  })

  it('30 秒ごとに新着件数を確認し、あればバナーを出す. 押すと onReload', async () => {
    vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval'] })
    timeline({ '': page(posts(1), null, { newestCursor: 'n1' }) })
    const counts = recorder()
    server.use(
      http.get('/api/posts/new-count', async ({ request }) => {
        await counts.record(request)
        return HttpResponse.json({ count: 3 })
      }),
    )
    const onReload = vi.fn()
    const { user } = renderWithProviders(<Timeline tab="all" onReload={onReload} />)
    await waitFor(() => expect(bodies()).toHaveLength(1))
    expect(screen.queryByText(/最新投稿があります/)).not.toBeInTheDocument()

    act(() => vi.advanceTimersByTime(30_000))

    const banner = await screen.findByRole('button', { name: /3件の最新投稿があります/ })
    expect(Object.fromEntries(counts.requests[0].url.searchParams)).toEqual({ tab: 'all', since: 'n1' })
    await user.click(banner)
    expect(onReload).toHaveBeenCalledTimes(1)
  })
})

describe('UserPostList（プロフィールの投稿一覧. F03）', () => {
  it('そのユーザーの投稿を表示し、0 件なら「まだ投稿がありません」', async () => {
    server.use(
      http.get('/api/users/bob/posts', () => HttpResponse.json(page(posts(2), null))),
      http.get('/api/users/carol/posts', () => HttpResponse.json(page([], null))),
    )

    const { unmount } = renderWithProviders(<UserPostList handle="bob" />)
    await waitFor(() => expect(bodies()).toEqual(['投稿1', '投稿2']))
    unmount()

    renderWithProviders(<UserPostList handle="carol" />)
    expect(await screen.findByText('まだ投稿がありません')).toBeInTheDocument()
  })

  it('自分の投稿を削除したら一覧から除く', async () => {
    const mine = postFactory({ id: 1, body: '消す投稿', author: { handle: 'me', displayName: 'わたし' } })
    server.use(
      http.get('/api/users/me/posts', () => HttpResponse.json(page([mine], null))),
      http.delete('/api/posts/1', () => new HttpResponse(null, { status: 204 })),
    )
    const { user } = renderWithProviders(<UserPostList handle="me" />)
    await screen.findByText('消す投稿')

    await user.click(screen.getByRole('button', { name: 'メニュー' }))
    await user.click(screen.getByRole('menuitem', { name: '削除' }))
    await user.click(screen.getByRole('button', { name: '削除する' }))

    await waitFor(() => expect(screen.queryByText('消す投稿')).not.toBeInTheDocument())
    expect(screen.getByText('まだ投稿がありません')).toBeInTheDocument()
  })
})
