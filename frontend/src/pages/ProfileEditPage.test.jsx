import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { beforeEach, describe, expect, it } from 'vitest'
import { imageFile, me, page } from '../test/factories.js'
import { currentPath, renderApp } from '../test/render.jsx'
import { loginAs } from '../test/session.js'
import { errorResponse, fieldError, http, HttpResponse, recorder, server } from '../test/server.js'

const displayName = () => screen.getByRole('textbox', { name: /表示名/ })
const bio = () => screen.getByRole('textbox', { name: '自己紹介' })
/** 編集中のアイコン（ナビにも自分のアイコンがあるので、編集欄の中だけを探す）. */
const editingAvatar = () => within(document.querySelector('.avatar-edit')).getByRole('img', { name: 'わたしのアイコン' })
const save = () => screen.getByRole('button', { name: /^保存/ })
const chooseAvatar = (container, file) =>
  fireEvent.change(container.querySelector('input[type="file"]'), { target: { files: [file] } })

/** S06 プロフィール編集（F04・F12）. */
describe('ProfileEditPage', () => {
  let updates

  beforeEach(() => {
    loginAs(me({ bio: '前の自己紹介', avatarUrl: 'https://img/old' }))
    updates = recorder()
    server.use(
      http.put('/api/users/me', async ({ request }) => {
        await updates.record(request)
        const body = await request.json()
        return HttpResponse.json(
          me({
            displayName: body.displayName,
            bio: body.bio || null,
            avatarUrl: body.removeAvatar ? null : body.avatarKey ? 'https://img/new' : 'https://img/old',
          }),
        )
      }),
      http.get('/api/users/me', () => HttpResponse.json(me())),
      http.get('/api/users/me/posts', () => HttpResponse.json(page([], null))),
    )
  })

  it('今の表示名・自己紹介を入れて開き、ID は変更できない', async () => {
    renderApp('/settings/profile')

    expect(await screen.findByRole('textbox', { name: /表示名/ })).toHaveValue('わたし')
    expect(bio()).toHaveValue('前の自己紹介')
    expect(screen.getByText('@me', { selector: '.readonly' })).toBeInTheDocument()
    expect(screen.getByText('ID は変更できません')).toBeInTheDocument()
    expect(screen.getByText('3/30')).toBeInTheDocument()
  })

  it('保存すると表示名・自己紹介を送り、ナビの表示名も変えてプロフィールへ戻る', async () => {
    const { user } = renderApp('/settings/profile')
    await user.clear(await screen.findByRole('textbox', { name: /表示名/ }))
    await user.type(displayName(), '新しい名前')

    await user.click(save())

    await waitFor(() => expect(currentPath(screen)).toBe('/users/me'))
    // アイコンを変えないときは avatarKey を送らない
    expect(updates.requests[0].body).toEqual({ displayName: '新しい名前', bio: '前の自己紹介', removeAvatar: false })
    expect(screen.getByText('プロフィールを保存しました')).toHaveAttribute('role', 'status')
    expect(document.querySelector('.me-chip')).toHaveTextContent('新しい名前')
  })

  it('表示名が空・31 文字、自己紹介が 161 文字なら送信しない（境界値）', async () => {
    const { user } = renderApp('/settings/profile')
    await user.clear(await screen.findByRole('textbox', { name: /表示名/ }))

    await user.click(save())
    expect(screen.getByText('表示名を入力してください')).toBeInTheDocument()

    await user.type(displayName(), 'あ'.repeat(31))
    await user.clear(bio())
    await user.click(bio())
    await user.paste('あ'.repeat(161))
    await user.click(save())

    expect(screen.getByText('表示名は30文字以内で入力してください')).toBeInTheDocument()
    expect(screen.getByText('自己紹介は160文字以内で入力してください')).toBeInTheDocument()
    expect(updates.requests).toHaveLength(0)
  })

  it('アイコンを選ぶとアップロードしてプレビューし、保存時にそのキーを送る', async () => {
    server.use(
      http.post('/api/images', () => HttpResponse.json({ imageKey: 'avatars/1/new.png', url: 'https://img/preview' })),
    )
    const { user, container } = renderApp('/settings/profile')
    await screen.findByRole('textbox', { name: /表示名/ })

    chooseAvatar(container, imageFile('new.png'))

    await waitFor(() =>
      expect(editingAvatar()).toHaveAttribute('src', 'https://img/preview'),
    )
    await user.click(save())
    await waitFor(() => expect(updates.requests).toHaveLength(1))
    expect(updates.requests[0].body).toMatchObject({ avatarKey: 'avatars/1/new.png', removeAvatar: false })
  })

  it('「既定のアイコンに戻す」を押して保存すると removeAvatar を送る', async () => {
    const { user } = renderApp('/settings/profile')

    await user.click(await screen.findByRole('button', { name: '既定のアイコンに戻す' }))

    expect(editingAvatar()).toHaveTextContent('わ')
    expect(screen.queryByRole('button', { name: '既定のアイコンに戻す' })).not.toBeInTheDocument()
    await user.click(save())
    await waitFor(() => expect(updates.requests[0].body).toMatchObject({ removeAvatar: true }))
    expect(updates.requests[0].body).not.toHaveProperty('avatarKey')
  })

  it('対応していない画像・アップロードの失敗はメッセージを出す', async () => {
    server.use(http.post('/api/images', () => errorResponse(415, 'UNSUPPORTED_IMAGE_TYPE', 'jpeg・png・gif・webp のみ使えます')))
    const { container } = renderApp('/settings/profile')
    await screen.findByRole('textbox', { name: /表示名/ })

    chooseAvatar(container, imageFile('a.svg', 'image/svg+xml'))
    expect(screen.getByRole('alert')).toHaveTextContent('jpeg・png・gif・webp のみ使えます')

    chooseAvatar(container, imageFile('fake.png'))
    expect(await screen.findByRole('alert')).toHaveTextContent('jpeg・png・gif・webp のみ使えます')
  })

  it('アップロード中は「アップロード中…」で、保存も押せない', async () => {
    let release
    server.use(
      http.post('/api/images', async () => {
        await new Promise((r) => (release = r))
        return HttpResponse.json({ imageKey: 'k', url: 'u' })
      }),
    )
    const { container } = renderApp('/settings/profile')
    await screen.findByRole('textbox', { name: /表示名/ })

    chooseAvatar(container, imageFile('a.png'))

    expect(await screen.findByRole('button', { name: 'アップロード中…' })).toBeDisabled()
    expect(save()).toBeDisabled()
    await waitFor(() => expect(release).toBeTypeOf('function'))
    release()
    await waitFor(() => expect(save()).toBeEnabled())
  })

  it('サーバーの入力エラーは項目ごとに出す（アイコンのエラーはアイコンの欄）', async () => {
    server.use(http.put('/api/users/me', () => fieldError('avatarKey', '画像が不正です')))
    const { user } = renderApp('/settings/profile')
    await screen.findByRole('textbox', { name: /表示名/ })

    await user.click(save())

    expect(await screen.findByRole('alert')).toHaveTextContent('画像が不正です')
    expect(currentPath(screen)).toBe('/settings/profile')
    expect(save()).toBeEnabled()
  })

  it('キャンセルでプロフィールへ戻る', async () => {
    const { user } = renderApp('/settings/profile')

    await user.click(await screen.findByRole('link', { name: 'キャンセル' }))

    expect(currentPath(screen)).toBe('/users/me')
  })
})
