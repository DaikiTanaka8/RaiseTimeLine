import { screen, waitFor, within } from '@testing-library/react'
import { useState } from 'react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { post as postFactory } from '../test/factories.js'
import { currentPath, renderWithProviders } from '../test/render.jsx'
import { errorResponse, fieldError, http, HttpResponse, server } from '../test/server.js'
import PostCard from './PostCard.jsx'

function Harness({ initial, mode, onGone, onDeleted }) {
  const [post, setPost] = useState(initial)
  return (
    <PostCard
      post={post}
      mode={mode}
      onChange={(patch) => setPost((p) => ({ ...p, ...patch }))}
      onGone={onGone}
      onDeleted={onDeleted}
    />
  )
}

const mine = (overrides) =>
  postFactory({ author: { handle: 'me', displayName: 'わたし', avatarUrl: null }, ...overrides })

/** 投稿カード（docs/画面設計.md 3 章. F06・F08・F11）. */
describe('PostCard', () => {
  let onGone
  let onDeleted

  beforeEach(() => {
    onGone = vi.fn()
    onDeleted = vi.fn()
  })

  const renderCard = (post, mode = 'list') =>
    renderWithProviders(<Harness initial={post} mode={mode} onGone={onGone} onDeleted={onDeleted} />)

  describe('表示', () => {
    it('投稿者・本文・相対時刻・コメント数・いいねを表示する', () => {
      renderCard(postFactory({ body: '1行目\n2行目', commentCount: 3, likeCount: 4 }))

      expect(screen.getByRole('link', { name: 'アリス' })).toHaveAttribute('href', '/users/alice')
      expect(screen.getByText('@alice')).toBeInTheDocument()
      expect(screen.getByText(/1行目/)).toHaveTextContent('1行目 2行目')
      expect(screen.getByRole('link', { name: 'コメント 3件' })).toHaveAttribute('href', '/posts/1')
      expect(screen.getByRole('button', { name: 'いいね 4件' })).toBeInTheDocument()
      expect(screen.getByRole('time')).toHaveAttribute('title', '2026/11/01 12:00')
    })

    it('閲覧数・インプレッション・リポストは表示しない（差別化ポイント）', () => {
      const { container } = renderCard(postFactory())

      expect(container.textContent).not.toMatch(/閲覧|表示回数|インプレッション|リポスト|リツイート|引用/)
      expect(container.textContent).not.toMatch(/view|impression|repost|retweet/i)
      expect(screen.getAllByRole('button').map((b) => b.getAttribute('aria-label'))).toEqual(['いいね 0件'])
    })

    it('編集された投稿には「編集済み」を表示する（R08）', () => {
      renderCard(postFactory({ edited: true }))

      expect(screen.getByText('・編集済み')).toBeInTheDocument()
    })

    it('本文の HTML はそのまま文字として表示する（XSS 対策）', () => {
      const { container } = renderCard(postFactory({ body: '<img src=x onerror=alert(1)>' }))

      expect(screen.getByText('<img src=x onerror=alert(1)>')).toBeInTheDocument()
      expect(container.querySelector('.post-body img')).toBeNull()
    })

    it('投稿詳細（mode=detail）では日時を秒まで表示し、コメント数はリンクにしない', () => {
      renderCard(postFactory({ edited: true, commentCount: 2 }), 'detail')

      expect(screen.getByText('2026/11/01 12:00:00')).toBeInTheDocument()
      expect(screen.queryByRole('link', { name: /コメント/ })).not.toBeInTheDocument()
      expect(screen.getByLabelText('コメント 2件')).toBeInTheDocument()
      expect(screen.getByText('・編集済み')).toBeInTheDocument()
    })
  })

  describe('カードを押したときの移動', () => {
    it('一覧ではカードのどこを押しても投稿詳細へ移る', async () => {
      const { user } = renderCard(postFactory({ id: 7 }))

      await user.click(screen.getByText('本文'))

      expect(currentPath(screen)).toBe('/posts/7')
    })

    it('投稿者の名前を押すとプロフィールへ移る（詳細へは移らない）', async () => {
      const { user } = renderCard(postFactory())

      await user.click(screen.getByRole('link', { name: 'アリス' }))

      expect(currentPath(screen)).toBe('/users/alice')
    })

    it('文字を選択しているときは移らない', async () => {
      vi.spyOn(window, 'getSelection').mockReturnValue({ toString: () => '本文' })
      const { user } = renderCard(postFactory())

      await user.click(screen.getByText('本文'))

      expect(currentPath(screen)).toBe('/')
    })

    it('いいねを押しても移らない', async () => {
      server.use(http.post('/api/posts/1/like', () => HttpResponse.json({ likeCount: 1, likedByMe: true })))
      const { user } = renderCard(postFactory())

      await user.click(screen.getByRole('button', { name: /いいね/ }))

      expect(currentPath(screen)).toBe('/')
    })

    it('投稿詳細ではカードを押しても移らない', async () => {
      const { user } = renderCard(postFactory(), 'detail')

      await user.click(screen.getByText('本文'))

      expect(currentPath(screen)).toBe('/')
    })

    it('画像を押すと拡大表示し、詳細へは移らない', async () => {
      const { user } = renderCard(postFactory({ images: [{ url: 'https://img/1', sortOrder: 0 }] }))

      await user.click(screen.getByRole('button', { name: '画像 1/1 を拡大' }))

      expect(screen.getByRole('dialog', { name: '画像の拡大表示' })).toBeInTheDocument()
      expect(currentPath(screen)).toBe('/')
    })
  })

  describe('本人用メニュー（F06）', () => {
    it.each([
      ['他人の投稿', postFactory(), false],
      ['自分の投稿', mine(), true],
      ['自分の投稿（handle の大文字小文字が違う）', mine({ author: { handle: 'ME', displayName: 'わたし' } }), true],
    ])('%s → メニューを表示 %s', (_, post, shown) => {
      renderCard(post)

      expect(!!screen.queryByRole('button', { name: 'メニュー' })).toBe(shown)
    })

    it('編集: その場で本文を直して保存すると更新し、トーストを出す', async () => {
      server.use(
        http.put('/api/posts/1', async ({ request }) =>
          HttpResponse.json(mine({ body: (await request.json()).body, edited: true })),
        ),
      )
      const { user } = renderCard(mine())

      await user.click(screen.getByRole('button', { name: 'メニュー' }))
      await user.click(screen.getByRole('menuitem', { name: '編集' }))
      const editor = screen.getByRole('textbox', { name: '本文を編集' })
      expect(editor).toHaveValue('本文')
      expect(screen.queryByRole('button', { name: 'メニュー' })).not.toBeInTheDocument()

      // 編集中はカードを押しても詳細へ移らない
      await user.click(editor)
      expect(currentPath(screen)).toBe('/')

      await user.clear(editor)
      await user.type(editor, '直した本文')
      await user.click(screen.getByRole('button', { name: '保存' }))

      expect(await screen.findByText('直した本文')).toBeInTheDocument()
      expect(screen.getByRole('status')).toHaveTextContent('投稿を更新しました')
      expect(screen.getByText('・編集済み')).toBeInTheDocument()
      expect(screen.queryByRole('textbox', { name: '本文を編集' })).not.toBeInTheDocument()
    })

    it('画像付きの投稿は本文を空にして保存できる・画像なしは空にできない（R02）', async () => {
      const { user, unmount } = renderCard(mine())
      await user.click(screen.getByRole('button', { name: 'メニュー' }))
      await user.click(screen.getByRole('menuitem', { name: '編集' }))
      await user.clear(screen.getByRole('textbox', { name: '本文を編集' }))
      expect(screen.getByRole('button', { name: '保存' })).toBeDisabled()
      unmount()

      const second = renderCard(mine({ images: [{ url: 'https://img/1', sortOrder: 0 }] }))
      await second.user.click(screen.getByRole('button', { name: 'メニュー' }))
      await second.user.click(screen.getByRole('menuitem', { name: '編集' }))
      await second.user.clear(screen.getByRole('textbox', { name: '本文を編集' }))
      expect(screen.getByRole('button', { name: '保存' })).toBeEnabled()
    })

    it.each([
      [404, () => errorResponse(404, 'NOT_FOUND'), 'onGone'],
      [403, () => errorResponse(403, 'FORBIDDEN'), 'この操作は許可されていません'],
      [400, () => fieldError('body', '280文字以内で入力してください'), '280文字以内で入力してください'],
    ])('編集の保存が %i なら適切に知らせる', async (status, response, expected) => {
      server.use(http.put('/api/posts/1', response))
      const { user } = renderCard(mine())
      await user.click(screen.getByRole('button', { name: 'メニュー' }))
      await user.click(screen.getByRole('menuitem', { name: '編集' }))

      await user.click(screen.getByRole('button', { name: '保存' }))

      if (expected === 'onGone') {
        await waitFor(() => expect(onGone).toHaveBeenCalledTimes(1))
      } else {
        expect(await screen.findByRole('alert')).toHaveTextContent(expected)
      }
      // 403 は編集欄を閉じ、400 は編集を続けられる
      expect(!!screen.queryByRole('textbox', { name: '本文を編集' })).toBe(status !== 403)
    })

    it('削除: 確認ダイアログでキャンセルすると削除しない', async () => {
      const { user } = renderCard(mine())
      await user.click(screen.getByRole('button', { name: 'メニュー' }))
      await user.click(screen.getByRole('menuitem', { name: '削除' }))

      const dialog = screen.getByRole('alertdialog')
      expect(dialog).toHaveTextContent('この投稿を削除しますか？画像・コメント・いいねも削除されます')
      await user.click(within(dialog).getByRole('button', { name: 'キャンセル' }))

      expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
      expect(onDeleted).not.toHaveBeenCalled()
      expect(currentPath(screen)).toBe('/')
    })

    it('削除: 確認して削除すると onDeleted を呼び、トーストを出す（ダイアログを押しても詳細へ移らない）', async () => {
      server.use(http.delete('/api/posts/1', () => new HttpResponse(null, { status: 204 })))
      const { user } = renderCard(mine())
      await user.click(screen.getByRole('button', { name: 'メニュー' }))
      await user.click(screen.getByRole('menuitem', { name: '削除' }))

      await user.click(screen.getByRole('button', { name: '削除する' }))

      await waitFor(() => expect(onDeleted).toHaveBeenCalledTimes(1))
      expect(screen.getByRole('status')).toHaveTextContent('投稿を削除しました')
      expect(currentPath(screen)).toBe('/')
    })

    it.each([
      [404, null, 'onGone'],
      [403, 'この操作は許可されていません', null],
      [500, '投稿を削除できませんでした', null],
      [401, null, null],
    ])('削除が %i なら トースト=%s・%s', async (status, toast, callback) => {
      server.use(
        http.delete('/api/posts/1', () => errorResponse(status, 'X')),
        http.post('/api/auth/refresh', () => errorResponse(401, 'UNAUTHORIZED')),
      )
      const { user } = renderCard(mine())
      await user.click(screen.getByRole('button', { name: 'メニュー' }))
      await user.click(screen.getByRole('menuitem', { name: '削除' }))

      await user.click(screen.getByRole('button', { name: '削除する' }))

      if (toast) {
        expect(await screen.findByRole('alert')).toHaveTextContent(toast)
      } else {
        await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
        await new Promise((r) => setTimeout(r, 50))
        expect(screen.queryByRole('alert')).not.toBeInTheDocument()
      }
      expect(onGone).toHaveBeenCalledTimes(callback === 'onGone' ? 1 : 0)
      expect(onDeleted).not.toHaveBeenCalled()
    })
  })
})
