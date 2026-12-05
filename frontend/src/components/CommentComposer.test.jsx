import { screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { comment as commentFactory } from '../test/factories.js'
import { renderWithProviders } from '../test/render.jsx'
import { errorResponse, fieldError, http, HttpResponse, recorder, server } from '../test/server.js'
import CommentComposer from './CommentComposer.jsx'

const textarea = () => screen.getByRole('textbox', { name: 'コメント' })
const submit = () => screen.getByRole('button', { name: /コメントする|送信中…/ })
const counter = () => screen.getByText(/\/140$/)

/** コメント入力欄（F09）. 本文は 1〜140 文字（R03）. */
describe('CommentComposer', () => {
  let onCreated
  let onPostGone
  let log

  beforeEach(() => {
    onCreated = vi.fn()
    onPostGone = vi.fn()
    log = recorder()
    server.use(
      http.post('/api/posts/5/comments', async ({ request }) => {
        await log.record(request)
        return HttpResponse.json(commentFactory({ id: 50 }), { status: 201 })
      }),
    )
  })

  const renderComposer = () =>
    renderWithProviders(<CommentComposer postId={5} onCreated={onCreated} onPostGone={onPostGone} />)

  it('1 文字から送信でき、140 文字まで（絵文字も 1 文字）. 141 文字は送信できない（境界値）', async () => {
    const { user } = renderComposer()
    expect(submit()).toBeDisabled()

    await user.click(textarea())
    await user.paste('😀')
    expect(submit()).toBeEnabled()

    await user.paste('😀'.repeat(139))
    expect(counter()).toHaveTextContent('140/140')
    expect(submit()).toBeEnabled()

    await user.paste('a')
    expect(counter()).toHaveTextContent('141/140')
    expect(counter()).toHaveClass('over')
    expect(submit()).toBeDisabled()
  })

  it('空白だけでは送信できない', async () => {
    const { user } = renderComposer()
    await user.type(textarea(), '   ')

    expect(submit()).toBeDisabled()
  })

  it('送信すると本文だけを送り（コメントした人はサーバーがログイン情報から決める）、入力欄を空にする', async () => {
    const { user } = renderComposer()
    await user.type(textarea(), 'いいですね')

    await user.click(submit())

    await waitFor(() => expect(onCreated).toHaveBeenCalledWith(expect.objectContaining({ id: 50 })))
    expect(log.requests[0].body).toEqual({ body: 'いいですね' })
    expect(textarea()).toHaveValue('')
  })

  it('Ctrl+Enter で送信できる', async () => {
    const { user } = renderComposer()
    await user.type(textarea(), 'ショートカット')

    await user.keyboard('{Control>}{Enter}{/Control}')

    await waitFor(() => expect(onCreated).toHaveBeenCalledTimes(1))
  })

  it('投稿が削除されていたら（404）onPostGone を呼ぶ', async () => {
    server.use(http.post('/api/posts/5/comments', () => errorResponse(404, 'NOT_FOUND')))
    const { user } = renderComposer()
    await user.type(textarea(), '本文')

    await user.click(submit())

    await waitFor(() => expect(onPostGone).toHaveBeenCalledTimes(1))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('入力エラー（400）は入力欄の下に出し、入力は残す', async () => {
    server.use(http.post('/api/posts/5/comments', () => fieldError('body', '140文字以内で入力してください')))
    const { user } = renderComposer()
    await user.type(textarea(), '本文')

    await user.click(submit())

    expect(await screen.findByRole('alert')).toHaveTextContent('140文字以内で入力してください')
    expect(textarea()).toHaveValue('本文')
  })

  it('項目に紐づかないエラーは全体のメッセージを出す', async () => {
    server.use(http.post('/api/posts/5/comments', () => errorResponse(500, 'X', 'サーバーでエラーが発生しました')))
    const { user } = renderComposer()
    await user.type(textarea(), '本文')

    await user.click(submit())

    expect(await screen.findByRole('alert')).toHaveTextContent('サーバーでエラーが発生しました')
  })

  it('ログイン切れ（401）では何も出さない', async () => {
    server.use(
      http.post('/api/posts/5/comments', () => errorResponse(401, 'UNAUTHORIZED')),
      http.post('/api/auth/refresh', () => errorResponse(401, 'UNAUTHORIZED')),
    )
    const { user } = renderComposer()
    await user.type(textarea(), '本文')

    await user.click(submit())

    await waitFor(() => expect(submit()).toHaveTextContent('コメントする'))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(onPostGone).not.toHaveBeenCalled()
  })
})
