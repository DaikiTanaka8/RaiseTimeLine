import { screen, waitFor } from '@testing-library/react'
import { useState } from 'react'
import { describe, expect, it } from 'vitest'
import { user as userFactory } from '../test/factories.js'
import { renderWithProviders } from '../test/render.jsx'
import { errorResponse, http, HttpResponse, server } from '../test/server.js'
import FollowButton from './FollowButton.jsx'

function Harness({ initial }) {
  const [target, setTarget] = useState(initial)
  return (
    <>
      <FollowButton user={target} onChange={(patch) => setTarget((u) => ({ ...u, ...patch }))} />
      <p data-testid="count">{target.followerCount}</p>
    </>
  )
}

const bob = (overrides) => userFactory({ handle: 'bob', displayName: 'ボブ', ...overrides })
const count = () => screen.getByTestId('count').textContent

/** フォローボタン（F13）. 状態遷移: 未フォロー ⇄ フォロー中. 楽観的更新・連打対策・失敗時に元に戻す. */
describe('FollowButton', () => {
  it.each(['me', 'ME'])('自分（%s）には表示しない', (handle) => {
    renderWithProviders(<Harness initial={bob({ handle })} />)

    expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })

  it('未フォローなら「フォロー」. 押すとすぐにフォロー中・フォロワー+1にし、応答の件数で上書きする', async () => {
    let release
    server.use(
      http.post('/api/users/bob/follow', async () => {
        await new Promise((r) => (release = r))
        return HttpResponse.json({ followedByMe: true, followerCount: 8 })
      }),
    )
    const { user } = renderWithProviders(<Harness initial={bob({ followerCount: 3 })} />)
    const follow = screen.getByRole('button', { name: 'ボブをフォロー' })
    expect(follow).toHaveTextContent('フォロー')
    expect(follow).toHaveAttribute('aria-pressed', 'false')

    await user.click(follow)

    expect(screen.getByRole('button', { name: 'ボブをフォロー中（押すとフォロー解除）' })).toBeInTheDocument()
    expect(count()).toBe('4')
    await waitFor(() => expect(release).toBeTypeOf('function'))
    release()
    await waitFor(() => expect(count()).toBe('8'))
  })

  it('フォロー中なら「フォロー中」（マウスを乗せると「フォロー解除」）. 押すと解除する', async () => {
    server.use(
      http.delete('/api/users/bob/follow', () => HttpResponse.json({ followedByMe: false, followerCount: 2 })),
    )
    const { user } = renderWithProviders(<Harness initial={bob({ followedByMe: true, followerCount: 3 })} />)
    const following = screen.getByRole('button', { name: /フォロー中/ })
    expect(following).toHaveAttribute('aria-pressed', 'true')
    expect(following).toHaveTextContent('フォロー中フォロー解除')

    await user.click(following)

    expect(await screen.findByRole('button', { name: 'ボブをフォロー' })).toBeInTheDocument()
    await waitFor(() => expect(count()).toBe('2'))
  })

  it('フォロワー数が 0 のまま解除しても負の数にしない', async () => {
    server.use(
      http.delete('/api/users/bob/follow', () => HttpResponse.json({ followedByMe: false, followerCount: 0 })),
    )
    const { user } = renderWithProviders(<Harness initial={bob({ followedByMe: true, followerCount: 0 })} />)

    await user.click(screen.getByRole('button'))

    expect(count()).toBe('0')
  })

  it('応答を待っている間に押しても無視する（連打対策）', async () => {
    let calls = 0
    let release
    server.use(
      http.post('/api/users/bob/follow', async () => {
        calls += 1
        await new Promise((r) => (release = r))
        return HttpResponse.json({ followedByMe: true, followerCount: 1 })
      }),
    )
    const { user } = renderWithProviders(<Harness initial={bob()} />)

    await user.click(screen.getByRole('button'))
    await user.click(screen.getByRole('button'))

    await waitFor(() => expect(release).toBeTypeOf('function'))
    expect(calls).toBe(1)
    expect(count()).toBe('1')
    release()
  })

  it.each([
    [404, 'ユーザーが見つかりません'],
    [500, '操作に失敗しました'],
  ])('%i なら元に戻して「%s」のトーストを出す', async (status, message) => {
    server.use(http.post('/api/users/bob/follow', () => errorResponse(status, 'X')))
    const { user } = renderWithProviders(<Harness initial={bob({ followerCount: 3 })} />)

    await user.click(screen.getByRole('button'))

    expect(await screen.findByRole('alert')).toHaveTextContent(message)
    expect(screen.getByRole('button', { name: 'ボブをフォロー' })).toBeInTheDocument()
    expect(count()).toBe('3')
  })

  it('ログイン切れ（401）なら元に戻すだけでトーストは出さない', async () => {
    server.use(
      http.post('/api/users/bob/follow', () => errorResponse(401, 'UNAUTHORIZED')),
      http.post('/api/auth/refresh', () => errorResponse(401, 'UNAUTHORIZED')),
    )
    const { user } = renderWithProviders(<Harness initial={bob({ followerCount: 3 })} />)

    await user.click(screen.getByRole('button'))

    await waitFor(() => expect(count()).toBe('3'))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })
})
