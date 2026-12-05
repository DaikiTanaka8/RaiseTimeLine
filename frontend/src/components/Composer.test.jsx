import { fireEvent, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { imageFile, post as postFactory } from '../test/factories.js'
import { renderWithProviders } from '../test/render.jsx'
import { errorResponse, fieldError, http, HttpResponse, recorder, server } from '../test/server.js'
import Composer from './Composer.jsx'

const textarea = () => screen.getByRole('textbox', { name: '投稿本文' })
const submit = () => screen.getByRole('button', { name: /投稿する|投稿中…/ })
const counter = () => screen.getByText(/\/280$/)
const fileInput = (container) => container.querySelector('input[type="file"]')
const choose = (container, ...files) => fireEvent.change(fileInput(container), { target: { files } })

/**
 * 投稿フォーム（F05・F12）.
 *
 * 投稿ボタンを押せる条件（デシジョンテーブル）:
 * | 本文        | 画像         | 投稿中 | 結果   |
 * |-------------|--------------|--------|--------|
 * | 空          | なし         | -      | 押せない |
 * | 1〜280 文字 | -            | いいえ | 押せる |
 * | 281 文字〜  | -            | -      | 押せない |
 * | 空          | アップロード済み | いいえ | 押せる |
 * | -           | アップロード中   | -      | 押せない |
 * | -           | -            | はい   | 押せない |
 */
describe('Composer', () => {
  let onPosted
  let posts

  beforeEach(() => {
    onPosted = vi.fn()
    posts = recorder()
    server.use(
      http.post('/api/posts', async ({ request }) => {
        await posts.record(request)
        return HttpResponse.json(postFactory({ id: 99, body: (await request.json()).body }), { status: 201 })
      }),
    )
  })

  const renderComposer = () => renderWithProviders(<Composer onPosted={onPosted} />)

  describe('本文と文字数', () => {
    it('空なら投稿できない. 空白・改行だけも空として扱う', async () => {
      const { user } = renderComposer()
      expect(submit()).toBeDisabled()
      expect(counter()).toHaveTextContent('0/280')

      await user.type(textarea(), '   {Enter}  ')

      expect(counter()).toHaveTextContent('0/280')
      expect(submit()).toBeDisabled()
    })

    it('280 文字ちょうど（絵文字を含む）なら投稿でき、281 文字なら投稿できず赤字になる（境界値）', async () => {
      const { user } = renderComposer()
      await user.click(textarea())

      await user.paste('😀'.repeat(280))
      expect(counter()).toHaveTextContent('280/280')
      expect(counter()).not.toHaveClass('over')
      expect(submit()).toBeEnabled()

      await user.paste('a')
      expect(counter()).toHaveTextContent('281/280')
      expect(counter()).toHaveClass('over')
      expect(submit()).toBeDisabled()
    })

    it('投稿すると本文と空の画像を送り、onPosted に作成した投稿を渡して入力欄を空にする', async () => {
      const { user } = renderComposer()
      await user.type(textarea(), 'こんにちは')

      await user.click(submit())

      await waitFor(() => expect(onPosted).toHaveBeenCalledWith(expect.objectContaining({ id: 99 })))
      expect(posts.requests[0].body).toEqual({ body: 'こんにちは', imageKeys: [] })
      expect(textarea()).toHaveValue('')
      expect(counter()).toHaveTextContent('0/280')
    })

    it('Ctrl+Enter・⌘+Enter でも投稿できる', async () => {
      const { user } = renderComposer()
      await user.type(textarea(), 'ショートカット')
      await user.keyboard('{Control>}{Enter}{/Control}')
      await waitFor(() => expect(onPosted).toHaveBeenCalledTimes(1))

      await user.type(textarea(), 'Mac')
      await user.keyboard('{Meta>}{Enter}{/Meta}')
      await waitFor(() => expect(onPosted).toHaveBeenCalledTimes(2))
    })

    it('Enter だけでは投稿しない（改行になる）', async () => {
      const { user } = renderComposer()
      await user.type(textarea(), '1行目{Enter}2行目')

      expect(textarea()).toHaveValue('1行目\n2行目')
      expect(onPosted).not.toHaveBeenCalled()
    })

    it('投稿中は「投稿中…」でボタンを押せない', async () => {
      let release
      server.use(
        http.post('/api/posts', async () => {
          await new Promise((r) => (release = r))
          return HttpResponse.json(postFactory(), { status: 201 })
        }),
      )
      const { user } = renderComposer()
      await user.type(textarea(), '本文')

      await user.click(submit())

      expect(submit()).toHaveTextContent('投稿中…')
      expect(submit()).toBeDisabled()
      await waitFor(() => expect(release).toBeTypeOf('function'))
      release()
      await waitFor(() => expect(submit()).toHaveTextContent('投稿する'))
    })

    it.each([
      ['本文の項目エラー', () => fieldError('body', '280文字以内で入力してください'), '280文字以内で入力してください'],
      ['画像の項目エラー', () => fieldError('imageKeys', '画像が不正です'), '画像が不正です'],
      ['項目に紐づかないエラー', () => errorResponse(500, 'INTERNAL_ERROR', 'サーバーでエラーが発生しました'), 'サーバーでエラーが発生しました'],
      ['通信の失敗', () => HttpResponse.error(), '通信に失敗しました。時間をおいてもう一度お試しください'],
    ])('投稿に失敗したら（%s）メッセージを出し、入力は残す', async (_, response, message) => {
      server.use(http.post('/api/posts', response))
      const { user } = renderComposer()
      await user.type(textarea(), '本文')

      await user.click(submit())

      expect(await screen.findByRole('alert')).toHaveTextContent(message)
      expect(textarea()).toHaveValue('本文')
      expect(textarea()).toHaveAttribute('aria-invalid', 'true')
      expect(onPosted).not.toHaveBeenCalled()

      await user.type(textarea(), '!')
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    })
  })

  describe('画像（F12）', () => {
    let uploads

    beforeEach(() => {
      uploads = 0
      server.use(
        http.post('/api/images', () => {
          uploads += 1
          return HttpResponse.json({ imageKey: `posts/key-${uploads}.png`, url: 'https://signed' })
        }),
      )
    })

    it('選んだ画像はすぐにアップロードし、本文がなくても画像だけで投稿できる', async () => {
      let release
      server.use(
        http.post('/api/images', async () => {
          await new Promise((r) => (release = r))
          return HttpResponse.json({ imageKey: 'posts/a.png', url: 'https://signed' })
        }),
      )
      const { user, container } = renderComposer()

      choose(container, imageFile('a.png'))

      expect(screen.getByRole('img', { name: '添付画像 1' })).toHaveAttribute('src', 'blob:preview-1')
      expect(screen.getByText('アップロード中…')).toBeInTheDocument()
      expect(submit()).toBeDisabled()

      await waitFor(() => expect(release).toBeTypeOf('function'))
      release()
      await waitFor(() => expect(submit()).toBeEnabled())
      expect(screen.queryByText('アップロード中…')).not.toBeInTheDocument()

      await user.click(submit())
      await waitFor(() => expect(posts.requests[0].body).toEqual({ body: '', imageKeys: ['posts/a.png'] }))
    })

    it('画像は 4 枚まで. 5 枚選ぶと 4 枚だけ添付してメッセージを出す', async () => {
      const { container } = renderComposer()

      choose(container, ...Array.from({ length: 5 }, (_, i) => imageFile(`${i}.png`)))

      expect(screen.getByRole('alert')).toHaveTextContent('画像は4枚までです')
      expect(screen.getAllByRole('img', { name: /添付画像/ })).toHaveLength(4)
      await waitFor(() => expect(uploads).toBe(4))
      expect(screen.getByRole('button', { name: /画像を追加/ })).toHaveTextContent('画像を追加 (4/4)')
      expect(screen.getByRole('button', { name: /画像を追加/ })).toBeDisabled()
    })

    it('対応していない形式・5MB を超える画像は添付せずメッセージを出す', async () => {
      const { container } = renderComposer()

      choose(container, imageFile('a.pdf', 'application/pdf'))
      expect(screen.getByRole('alert')).toHaveTextContent('jpeg・png・gif・webp のみ使えます')

      choose(container, imageFile('big.png', 'image/png', 5 * 1024 * 1024 + 1))
      expect(screen.getByRole('alert')).toHaveTextContent('画像は5MB以下にしてください')

      expect(screen.queryByRole('img', { name: /添付画像/ })).not.toBeInTheDocument()
      expect(uploads).toBe(0)
    })

    it('アップロードに失敗した画像は取り除き、メッセージを出す', async () => {
      server.use(http.post('/api/images', () => new HttpResponse('Too Large', { status: 413 })))
      const { container } = renderComposer()

      choose(container, imageFile('a.png'))

      expect(await screen.findByRole('alert')).toHaveTextContent('画像は5MB以下にしてください')
      expect(screen.queryByRole('img', { name: /添付画像/ })).not.toBeInTheDocument()
      expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:preview-1')
    })

    it('× で添付を取り消すとプレビュー用の URL を解放する', async () => {
      const { user, container } = renderComposer()
      choose(container, imageFile('a.png'), imageFile('b.png'))
      await waitFor(() => expect(uploads).toBe(2))

      await user.click(screen.getByRole('button', { name: '添付画像 1 を取り消す' }))

      expect(screen.getAllByRole('img', { name: /添付画像/ })).toHaveLength(1)
      expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:preview-1')
    })

    it('投稿したら添付を空にしてプレビュー用の URL を解放する', async () => {
      const { user, container } = renderComposer()
      choose(container, imageFile('a.png'))
      await waitFor(() => expect(submit()).toBeEnabled())

      await user.click(submit())

      await waitFor(() => expect(onPosted).toHaveBeenCalled())
      expect(screen.queryByRole('img', { name: /添付画像/ })).not.toBeInTheDocument()
      expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:preview-1')
    })

    it('画面を離れたらプレビュー用の URL を解放する', async () => {
      const { container, unmount } = renderComposer()
      choose(container, imageFile('a.png'))
      await waitFor(() => expect(uploads).toBe(1))

      unmount()

      expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:preview-1')
    })
  })
})
