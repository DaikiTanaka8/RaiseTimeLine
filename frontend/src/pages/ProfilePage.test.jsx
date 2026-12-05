import { screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it } from 'vitest'
import { me, page, posts, user as userFactory, users } from '../test/factories.js'
import { currentPath, renderApp } from '../test/render.jsx'
import { loginAs } from '../test/session.js'
import { errorResponse, http, HttpResponse, recorder, server } from '../test/server.js'

const bob = (overrides) =>
  userFactory({
    handle: 'bob',
    displayName: 'ボブ',
    bio: 'よろしく',
    followingCount: 2,
    followerCount: 5,
    createdAt: '2026-10-31T16:00:00Z',
    ...overrides,
  })

const bodies = () => [...document.querySelectorAll('.post-body')].map((el) => el.textContent)

/** S05 プロフィール（F03・F13）. */
describe('ProfilePage', () => {
  beforeEach(() => {
    loginAs()
    server.use(http.get('/api/users/:handle/posts', () => HttpResponse.json(page(posts(2), null))))
  })

  it('表示名・@handle・自己紹介・登録日・フォロー数・フォロワー数と投稿を表示し、閲覧数は表示しない', async () => {
    server.use(http.get('/api/users/bob', () => HttpResponse.json(bob())))

    const { container } = renderApp('/users/bob')

    expect(await screen.findByRole('heading', { level: 2, name: 'ボブ' })).toBeInTheDocument()
    expect(screen.getByText('よろしく')).toBeInTheDocument()
    expect(screen.getByText('2026年11月1日に登録')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: '2 フォロー中' })).toHaveAttribute('href', '/users/bob/following')
    expect(screen.getByRole('link', { name: '5 フォロワー' })).toHaveAttribute('href', '/users/bob/followers')
    await waitFor(() => expect(bodies()).toEqual(['投稿1', '投稿2']))
    expect(container.textContent).not.toMatch(/閲覧|インプレッション/)
  })

  it('他人のプロフィールにはフォローボタンを出し、フォローするとフォロワー数が増える', async () => {
    server.use(
      http.get('/api/users/bob', () => HttpResponse.json(bob())),
      http.post('/api/users/bob/follow', () => HttpResponse.json({ followedByMe: true, followerCount: 6 })),
    )
    const { user } = renderApp('/users/bob')

    await user.click(await screen.findByRole('button', { name: 'ボブをフォロー' }))

    expect(await screen.findByRole('link', { name: '6 フォロワー' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'プロフィールを編集' })).not.toBeInTheDocument()
  })

  it('自分のプロフィールには「プロフィールを編集」を出し、フォローボタンは出さない（URL の大文字小文字は問わない）', async () => {
    server.use(http.get('/api/users/ME', () => HttpResponse.json(me())))

    renderApp('/users/ME')

    expect(await screen.findByRole('link', { name: 'プロフィールを編集' })).toHaveAttribute('href', '/settings/profile')
    expect(screen.queryByRole('button', { name: /フォロー/ })).not.toBeInTheDocument()
  })

  it('存在しないユーザーは 404 を表示する', async () => {
    server.use(http.get('/api/users/nobody', () => errorResponse(404, 'NOT_FOUND')))

    renderApp('/users/nobody')

    expect(await screen.findByRole('heading', { name: 'ページが見つかりません' })).toBeInTheDocument()
  })

  it('読み込みに失敗したら「再試行」で読み直せる', async () => {
    let fail = true
    server.use(http.get('/api/users/bob', () => (fail ? errorResponse(500, 'X') : HttpResponse.json(bob()))))
    const { user } = renderApp('/users/bob')
    await screen.findByText('読み込めませんでした')

    fail = false
    await user.click(screen.getByRole('button', { name: '再試行' }))

    expect(await screen.findByRole('heading', { level: 2, name: 'ボブ' })).toBeInTheDocument()
  })
})

/** S07 フォロー・フォロワー一覧（F14）. */
describe('FollowListPage', () => {
  let log

  beforeEach(() => {
    loginAs()
    log = recorder()
    server.use(
      http.get('/api/users/bob', () => HttpResponse.json(bob())),
      http.get('/api/users/bob/following', async ({ request }) => {
        await log.record(request)
        return HttpResponse.json(page(users(2), null))
      }),
      http.get('/api/users/bob/followers', async ({ request }) => {
        await log.record(request)
        return HttpResponse.json(page(users(1, 10), null))
      }),
    )
  })

  const names = () => [...document.querySelectorAll('.user-card .name')].map((el) => el.textContent)

  it('URL のタブ（フォロー中）を選択して一覧を表示する', async () => {
    renderApp('/users/bob/following')

    expect(await screen.findByRole('heading', { name: 'ボブ' })).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: 'フォロー中' })).toHaveAttribute('aria-selected', 'true')
    await waitFor(() => expect(names()).toEqual(['ユーザー1', 'ユーザー2']))
  })

  it('タブを押すとフォロワーの一覧に切り替える', async () => {
    const { user } = renderApp('/users/bob/following')
    await waitFor(() => expect(names()).toHaveLength(2))

    await user.click(screen.getByRole('tab', { name: 'フォロワー' }))

    await waitFor(() => expect(names()).toEqual(['ユーザー10']))
    expect(currentPath(screen)).toBe('/users/bob/followers')
    expect(log.requests.map((r) => r.url.pathname)).toEqual(['/api/users/bob/following', '/api/users/bob/followers'])
  })

  it.each([
    ['following', 'まだ誰もフォローしていません'],
    ['followers', 'まだフォロワーがいません'],
  ])('%s が 0 人なら「%s」', async (tab, message) => {
    server.use(http.get(`/api/users/bob/${tab}`, () => HttpResponse.json(page([], null))))

    renderApp(`/users/bob/${tab}`)

    expect(await screen.findByText(message)).toBeInTheDocument()
  })

  it('一覧のユーザーをフォローすると、そのカードのボタンが「フォロー中」になる', async () => {
    server.use(
      http.post('/api/users/user1/follow', () => HttpResponse.json({ followedByMe: true, followerCount: 1 })),
    )
    const { user } = renderApp('/users/bob/following')

    await user.click(await screen.findByRole('button', { name: 'ユーザー1をフォロー' }))

    expect(await screen.findByRole('button', { name: /ユーザー1をフォロー中/ })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'ユーザー2をフォロー' })).toBeInTheDocument()
  })

  it('存在しないユーザーは 404 を表示する', async () => {
    server.use(http.get('/api/users/nobody', () => errorResponse(404, 'NOT_FOUND')))

    renderApp('/users/nobody/followers')

    expect(await screen.findByRole('heading', { name: 'ページが見つかりません' })).toBeInTheDocument()
  })

  it('ヘッダーの読み込みに失敗したら「再試行」を出す', async () => {
    server.use(http.get('/api/users/bob', () => errorResponse(500, 'X')))

    renderApp('/users/bob/following')

    expect(await screen.findByRole('button', { name: '再試行' })).toBeInTheDocument()
  })
})
