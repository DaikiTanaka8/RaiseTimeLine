import { act, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { page, post as postFactory, posts } from '../test/factories.js'
import { triggerIntersection } from '../test/intersection.js'
import { renderApp } from '../test/render.jsx'
import { loginAs } from '../test/session.js'
import { http, HttpResponse, recorder, server } from '../test/server.js'

const bodies = () => [...document.querySelectorAll('.post-body')].map((el) => el.textContent)

/** S03 ホーム（F05 投稿作成・F07 タイムライン）. */
describe('HomePage', () => {
  let timeline

  beforeEach(() => {
    loginAs()
    timeline = recorder()
    server.use(
      http.get('/api/posts', async ({ request }) => {
        await timeline.record(request)
        const tab = new URL(request.url).searchParams.get('tab')
        return HttpResponse.json(page([postFactory({ id: 1, body: `${tab} の投稿` })], null, { newestCursor: 'n1' }))
      }),
    )
  })

  it('投稿フォームと「すべて」タブのタイムラインを表示する', async () => {
    renderApp('/')

    expect(await screen.findByRole('textbox', { name: '投稿本文' })).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: 'すべて' })).toHaveAttribute('aria-selected', 'true')
    await waitFor(() => expect(bodies()).toEqual(['all の投稿']))
  })

  it('「フォロー中」タブに切り替えるとフォロー中のタイムラインを読み込む', async () => {
    const { user } = renderApp('/')
    await waitFor(() => expect(bodies()).toEqual(['all の投稿']))

    await user.click(screen.getByRole('tab', { name: 'フォロー中' }))

    await waitFor(() => expect(bodies()).toEqual(['following の投稿']))
    expect(screen.getByRole('tab', { name: 'フォロー中' })).toHaveAttribute('aria-selected', 'true')
    expect(screen.getByRole('tab', { name: 'すべて' })).toHaveAttribute('aria-selected', 'false')
  })

  it('選択中のタブを押し直すと先頭から読み直す', async () => {
    const { user } = renderApp('/')
    await waitFor(() => expect(timeline.requests).toHaveLength(1))

    await user.click(screen.getByRole('tab', { name: 'すべて' }))

    await waitFor(() => expect(timeline.requests).toHaveLength(2))
    expect(timeline.requests[1].url.searchParams.has('cursor')).toBe(false)
  })

  it('投稿すると自分の投稿をタイムラインの先頭に追加する', async () => {
    server.use(
      http.post('/api/posts', () =>
        HttpResponse.json(postFactory({ id: 50, body: '今の投稿', author: { handle: 'me', displayName: 'わたし' } }), {
          status: 201,
        }),
      ),
    )
    const { user } = renderApp('/')
    await waitFor(() => expect(bodies()).toHaveLength(1))

    await user.type(screen.getByRole('textbox', { name: '投稿本文' }), '今の投稿')
    await user.click(screen.getByRole('button', { name: '投稿する' }))

    await waitFor(() => expect(bodies()).toEqual(['今の投稿', 'all の投稿']))
    expect(timeline.requests).toHaveLength(1)
  })

  it('新着バナーを押すと最上部へ移動して最新を読み込む', async () => {
    vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval'] })
    server.use(http.get('/api/posts/new-count', () => HttpResponse.json({ count: 2 })))
    const { user } = renderApp('/')
    await waitFor(() => expect(bodies()).toHaveLength(1))

    act(() => vi.advanceTimersByTime(30_000))
    await user.click(await screen.findByRole('button', { name: /2件の最新投稿があります/ }))

    expect(window.scrollTo).toHaveBeenCalledWith({ top: 0, behavior: 'smooth' })
    await waitFor(() => expect(timeline.requests).toHaveLength(2))
    expect(screen.queryByText(/最新投稿があります/)).not.toBeInTheDocument()
  })

  it('20 件より多い投稿は末尾までスクロールすると続きを読み込む（R14）', async () => {
    server.use(
      http.get('/api/posts', ({ request }) => {
        const cursor = new URL(request.url).searchParams.get('cursor')
        return HttpResponse.json(cursor ? page(posts(5, 21), null) : page(posts(20), 'c1', { newestCursor: 'n1' }))
      }),
    )
    renderApp('/')
    await waitFor(() => expect(bodies()).toHaveLength(20))

    act(() => triggerIntersection())

    await waitFor(() => expect(bodies()).toHaveLength(25))
    expect(new Set(bodies()).size).toBe(25)
  })
})
