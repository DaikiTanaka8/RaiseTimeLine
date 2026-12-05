import { screen, waitFor } from '@testing-library/react'
import { useState } from 'react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { post as postFactory } from '../test/factories.js'
import { renderWithProviders } from '../test/render.jsx'
import { errorResponse, http, HttpResponse, server } from '../test/server.js'
import LikeButton from './LikeButton.jsx'

/** onChange を投稿に反映する親（タイムラインの代わり）. */
function Harness({ initial, onGone }) {
  const [post, setPost] = useState(initial)
  return <LikeButton post={post} onChange={(patch) => setPost((p) => ({ ...p, ...patch }))} onGone={onGone} />
}

/** 応答を外から返すまで待たせる API. */
function heldResponse(method, path) {
  let release
  const gate = new Promise((resolve) => (release = resolve))
  let calls = 0
  server.use(
    http[method](path, async () => {
      calls += 1
      const response = await gate
      return response
    }),
  )
  return { release, calls: () => calls }
}

const button = () => screen.getByRole('button', { name: /いいね/ })

/**
 * いいねボタン（F11）. 状態遷移: 未いいね ⇄ いいね済み.
 * 楽観的更新（押した瞬間に表示を変え、応答の件数で上書き. 失敗したら元に戻す）.
 */
describe('LikeButton', () => {
  let onGone

  beforeEach(() => {
    onGone = vi.fn()
  })

  it('未いいねを押すと応答を待たずにいいね済み・件数+1にし、応答の件数（他の人の分も含む）で上書きする', async () => {
    const held = heldResponse('post', '/api/posts/1/like')
    const { user } = renderWithProviders(<Harness initial={postFactory({ likeCount: 2 })} onGone={onGone} />)
    expect(button()).toHaveAttribute('aria-pressed', 'false')
    expect(button()).toHaveAccessibleName('いいね 2件')

    await user.click(button())

    expect(button()).toHaveAttribute('aria-pressed', 'true')
    expect(button()).toHaveAccessibleName('いいね 3件')
    expect(button()).toHaveClass('liked', 'pop')

    held.release(HttpResponse.json({ likeCount: 10, likedByMe: true }))
    await waitFor(() => expect(button()).toHaveAccessibleName('いいね 10件'))
  })

  it('いいね済みを押すと解除して件数-1にする', async () => {
    server.use(http.delete('/api/posts/1/like', () => HttpResponse.json({ likeCount: 0, likedByMe: false })))
    const { user } = renderWithProviders(
      <Harness initial={postFactory({ likeCount: 1, likedByMe: true })} onGone={onGone} />,
    )

    await user.click(button())

    await waitFor(() => expect(button()).toHaveAttribute('aria-pressed', 'false'))
    expect(button()).toHaveAccessibleName('いいね 0件')
    expect(button()).not.toHaveClass('pop')
  })

  it('応答を待っている間に押しても無視する（連打対策）', async () => {
    const held = heldResponse('post', '/api/posts/1/like')
    const { user } = renderWithProviders(<Harness initial={postFactory()} onGone={onGone} />)

    await user.click(button())
    await user.click(button())
    await user.click(button())

    expect(held.calls()).toBe(1)
    expect(button()).toHaveAccessibleName('いいね 1件')
    held.release(HttpResponse.json({ likeCount: 1, likedByMe: true }))
    await waitFor(() => expect(button()).toBeEnabled())
  })

  it('失敗したら元に戻してエラーのトーストを出す', async () => {
    server.use(http.post('/api/posts/1/like', () => errorResponse(500, 'INTERNAL_ERROR')))
    const { user } = renderWithProviders(<Harness initial={postFactory({ likeCount: 2 })} onGone={onGone} />)

    await user.click(button())

    expect(await screen.findByRole('alert')).toHaveTextContent('いいねできませんでした')
    expect(button()).toHaveAttribute('aria-pressed', 'false')
    expect(button()).toHaveAccessibleName('いいね 2件')
    expect(onGone).not.toHaveBeenCalled()
  })

  it('投稿が削除されていたら（404）元に戻して onGone を呼ぶ', async () => {
    server.use(http.post('/api/posts/1/like', () => errorResponse(404, 'NOT_FOUND')))
    const { user } = renderWithProviders(<Harness initial={postFactory()} onGone={onGone} />)

    await user.click(button())

    await waitFor(() => expect(onGone).toHaveBeenCalledTimes(1))
    expect(button()).toHaveAttribute('aria-pressed', 'false')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('ログイン切れ（401）なら元に戻すだけでトーストは出さない（ログイン画面へ移るため）', async () => {
    server.use(
      http.post('/api/posts/1/like', () => errorResponse(401, 'UNAUTHORIZED')),
      http.post('/api/auth/refresh', () => errorResponse(401, 'UNAUTHORIZED')),
    )
    const { user } = renderWithProviders(<Harness initial={postFactory()} onGone={onGone} />)

    await user.click(button())

    await waitFor(() => expect(button()).toHaveAttribute('aria-pressed', 'false'))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(onGone).not.toHaveBeenCalled()
  })
})
