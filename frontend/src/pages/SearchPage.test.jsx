import { screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it } from 'vitest'
import { page, users } from '../test/factories.js'
import { currentPath, renderApp } from '../test/render.jsx'
import { loginAs } from '../test/session.js'
import { http, HttpResponse, recorder, server } from '../test/server.js'

const searchBox = () => screen.getByRole('searchbox', { name: 'ユーザー検索' })
const names = () => [...document.querySelectorAll('.user-card .name')].map((el) => el.textContent)

/** S08 ユーザー検索（F15）. */
describe('SearchPage', () => {
  let log

  beforeEach(() => {
    loginAs()
    log = recorder()
    server.use(
      http.get('/api/users/search', async ({ request }) => {
        await log.record(request)
        const q = new URL(request.url).searchParams.get('q')
        return HttpResponse.json(page(q === 'none' ? [] : users(2), null))
      }),
    )
  })

  const queries = () => log.requests.map((r) => r.url.searchParams.get('q'))

  it('検索語が空なら「新しく参加したユーザー」を表示し、入力欄にフォーカスする', async () => {
    renderApp('/search')

    expect(await screen.findByRole('heading', { name: '新しく参加したユーザー' })).toBeInTheDocument()
    await waitFor(() => expect(names()).toEqual(['ユーザー1', 'ユーザー2']))
    expect(queries()).toEqual([null])
    expect(searchBox()).toHaveFocus()
  })

  it('入力が 300ms 止まってから検索し、1 文字ごとには検索しない（デバウンス）', async () => {
    const { user } = renderApp('/search')
    await waitFor(() => expect(queries()).toEqual([null]))

    await user.type(searchBox(), 'tanaka')

    expect(currentPath(screen)).toBe('/search')
    await waitFor(() => expect(currentPath(screen)).toBe('/search?q=tanaka'))
    expect(await screen.findByRole('heading', { name: '「tanaka」の検索結果' })).toBeInTheDocument()
    await waitFor(() => expect(queries()).toEqual([null, 'tanaka']))
  })

  it('先頭の @ と前後の空白は除いて検索する', async () => {
    renderApp('/search?q=%20@tanaka%20')

    expect(await screen.findByRole('heading', { name: '「tanaka」の検索結果' })).toBeInTheDocument()
    await waitFor(() => expect(queries()).toEqual(['tanaka']))
    expect(searchBox()).toHaveValue(' @tanaka ')
  })

  it('Enter ではすぐに検索し、同じ語でも読み直す', async () => {
    const { user } = renderApp('/search?q=tanaka')
    await waitFor(() => expect(queries()).toEqual(['tanaka']))

    await user.type(searchBox(), '{Enter}')

    await waitFor(() => expect(queries()).toEqual(['tanaka', 'tanaka']))
  })

  it('検索ボタンでも検索できる', async () => {
    const { user } = renderApp('/search')
    await waitFor(() => expect(queries()).toEqual([null]))

    await user.type(searchBox(), 'bob')
    await user.click(screen.getByRole('button', { name: '検索' }))

    await waitFor(() => expect(queries()).toContain('bob'))
    expect(currentPath(screen)).toBe('/search?q=bob')
  })

  it('見つからなければ「該当するユーザーが見つかりません」', async () => {
    renderApp('/search?q=none')

    expect(await screen.findByText('該当するユーザーが見つかりません')).toBeInTheDocument()
  })

  it('ほかのユーザーがいなければ「まだほかのユーザーがいません」', async () => {
    server.use(http.get('/api/users/search', () => HttpResponse.json(page([], null))))

    renderApp('/search')

    expect(await screen.findByText('まだほかのユーザーがいません')).toBeInTheDocument()
  })

  it('検索語は 50 文字までしか入力できない', async () => {
    renderApp('/search')

    expect(await screen.findByRole('searchbox')).toHaveAttribute('maxLength', '50')
  })

  it('入力を消すと URL から q を外して新しく参加したユーザーに戻る', async () => {
    const { user } = renderApp('/search?q=tanaka')
    await screen.findByRole('heading', { name: '「tanaka」の検索結果' })

    await user.clear(searchBox())

    await waitFor(() => expect(currentPath(screen)).toBe('/search'))
    expect(await screen.findByRole('heading', { name: '新しく参加したユーザー' })).toBeInTheDocument()
  })

  it('ナビの「ユーザーを探す」で URL が変わったら入力欄も合わせる', async () => {
    const { user } = renderApp('/search?q=tanaka')
    await screen.findByRole('heading', { name: '「tanaka」の検索結果' })

    await user.click(screen.getByRole('link', { name: 'ユーザーを探す' }))

    await waitFor(() => expect(searchBox()).toHaveValue(''))
  })
})
