import { screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { comment as commentFactory } from '../test/factories.js'
import { renderWithProviders } from '../test/render.jsx'
import { errorResponse, http, HttpResponse, server } from '../test/server.js'
import CommentCard from './CommentCard.jsx'

const mine = (overrides) =>
  commentFactory({ author: { handle: 'me', displayName: 'わたし', avatarUrl: null }, ...overrides })

/** コメントカード（F10）. 編集・削除はコメントした本人のみ（R07）. 返信・いいねはない（R05）. */
describe('CommentCard', () => {
  let onUpdated
  let onRemoved

  beforeEach(() => {
    onUpdated = vi.fn()
    onRemoved = vi.fn()
    server.use(http.post('/api/auth/refresh', () => errorResponse(401, 'UNAUTHORIZED')))
  })

  const renderCard = (comment) =>
    renderWithProviders(<CommentCard comment={comment} onUpdated={onUpdated} onRemoved={onRemoved} />)

  const openMenu = async (user, item) => {
    await user.click(screen.getByRole('button', { name: 'メニュー' }))
    await user.click(screen.getByRole('menuitem', { name: item }))
  }

  it('コメントした人・本文・相対時刻を表示し、返信やいいねのボタンはない', () => {
    renderCard(commentFactory({ edited: true }))

    expect(screen.getByRole('link', { name: 'ボブ' })).toHaveAttribute('href', '/users/bob')
    expect(screen.getByText('コメント')).toBeInTheDocument()
    expect(screen.getByText('・編集済み')).toBeInTheDocument()
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })

  it('自分のコメントにだけメニューを出す（投稿者でも他人のコメントは編集できない）', () => {
    const { unmount } = renderCard(commentFactory())
    expect(screen.queryByRole('button', { name: 'メニュー' })).not.toBeInTheDocument()
    unmount()

    renderCard(mine())
    expect(screen.getByRole('button', { name: 'メニュー' })).toBeInTheDocument()
  })

  it('編集: 140 文字まで. 保存すると onUpdated に更新後のコメントを渡す', async () => {
    server.use(
      http.put('/api/comments/1', async ({ request }) =>
        HttpResponse.json(mine({ body: (await request.json()).body, edited: true })),
      ),
    )
    const { user } = renderCard(mine())
    await openMenu(user, '編集')
    const editor = screen.getByRole('textbox', { name: '本文を編集' })
    expect(screen.getByText('4/140')).toBeInTheDocument()

    await user.clear(editor)
    await user.type(editor, '直した')
    await user.click(screen.getByRole('button', { name: '保存' }))

    await waitFor(() => expect(onUpdated).toHaveBeenCalledWith(expect.objectContaining({ body: '直した' })))
    expect(screen.getByRole('status')).toHaveTextContent('コメントを更新しました')
  })

  it('編集: 空にすると保存できない', async () => {
    const { user } = renderCard(mine())
    await openMenu(user, '編集')

    await user.clear(screen.getByRole('textbox', { name: '本文を編集' }))

    expect(screen.getByRole('button', { name: '保存' })).toBeDisabled()
  })

  it.each([
    [404, 'コメントは削除されています', true],
    [403, 'この操作は許可されていません', false],
  ])('編集の保存が %i なら「%s」（一覧から除く=%s）', async (status, message, removed) => {
    server.use(http.put('/api/comments/1', () => errorResponse(status, 'X')))
    const { user } = renderCard(mine())
    await openMenu(user, '編集')

    await user.click(screen.getByRole('button', { name: '保存' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(message)
    expect(onRemoved).toHaveBeenCalledTimes(removed ? 1 : 0)
  })

  it('削除: 確認して削除すると onRemoved にコメントの id を渡す', async () => {
    server.use(http.delete('/api/comments/1', () => new HttpResponse(null, { status: 204 })))
    const { user } = renderCard(mine())
    await openMenu(user, '削除')
    expect(screen.getByRole('alertdialog')).toHaveTextContent('このコメントを削除しますか？')

    await user.click(screen.getByRole('button', { name: '削除する' }))

    await waitFor(() => expect(onRemoved).toHaveBeenCalledWith(1))
    expect(screen.getByRole('status')).toHaveTextContent('コメントを削除しました')
  })

  it.each([
    [404, 'コメントは削除されています', true],
    [403, 'この操作は許可されていません', false],
    [500, 'コメントを削除できませんでした', false],
  ])('削除が %i なら「%s」（一覧から除く=%s）', async (status, message, removed) => {
    server.use(http.delete('/api/comments/1', () => errorResponse(status, 'X')))
    const { user } = renderCard(mine())
    await openMenu(user, '削除')

    await user.click(screen.getByRole('button', { name: '削除する' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(message)
    expect(onRemoved).toHaveBeenCalledTimes(removed ? 1 : 0)
  })

  it('削除がログイン切れ（401）なら何も出さない', async () => {
    server.use(http.delete('/api/comments/1', () => errorResponse(401, 'UNAUTHORIZED')))
    const { user } = renderCard(mine())
    await openMenu(user, '削除')

    await user.click(screen.getByRole('button', { name: '削除する' }))

    await new Promise((r) => setTimeout(r, 50))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(onRemoved).not.toHaveBeenCalled()
  })
})
