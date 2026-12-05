import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { activeObservers, triggerIntersection } from '../test/intersection.js'
import { user as userFactory } from '../test/factories.js'
import { currentPath, renderWithProviders } from '../test/render.jsx'
import { avatarColors } from '../utils/avatar.js'
import AuthLayout from './AuthLayout.jsx'
import Avatar from './Avatar.jsx'
import FormField from './FormField.jsx'
import InfiniteScrollSentinel from './InfiniteScrollSentinel.jsx'
import ListStatus from './ListStatus.jsx'
import LoadError from './LoadError.jsx'
import Loading from './Loading.jsx'
import NewPostsBanner from './NewPostsBanner.jsx'
import PageHead from './PageHead.jsx'
import UserCard from './UserCard.jsx'

describe('NewPostsBanner（新着バナー. F07）', () => {
  it.each([
    [0, null],
    [-1, null],
    [1, '1件の最新投稿があります'],
    [99, '99件の最新投稿があります'],
    [100, '100件以上の最新投稿があります'],
    [101, '100件以上の最新投稿があります'],
  ])('%i 件 → %s', (count, label) => {
    render(<NewPostsBanner count={count} onClick={() => {}} />)

    if (label) expect(screen.getByRole('button')).toHaveTextContent(label)
    else expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })

  it('押すと onClick を呼ぶ', async () => {
    const onClick = vi.fn()
    render(<NewPostsBanner count={3} onClick={onClick} />)

    await userEvent.click(screen.getByRole('button'))

    expect(onClick).toHaveBeenCalledTimes(1)
  })
})

describe('ListStatus（一覧の末尾の表示）', () => {
  const renderStatus = (status, itemCount, extra = {}) =>
    render(
      <ListStatus
        status={status}
        itemCount={itemCount}
        onLoadMore={extra.onLoadMore ?? (() => {})}
        onRetry={extra.onRetry ?? (() => {})}
        emptyMessage="まだ投稿がありません"
        emptyAction={extra.emptyAction}
      />,
    )

  it('続きがある（idle）なら無限スクロールの目印を置き、見えたら続きを読み込む', () => {
    const onLoadMore = vi.fn()
    const { container } = renderStatus('idle', 20, { onLoadMore })

    expect(container.querySelector('.list-sentinel')).toBeInTheDocument()
    triggerIntersection(true)
    expect(onLoadMore).toHaveBeenCalledTimes(1)
  })

  it('読み込み中はスピナー', () => {
    renderStatus('loading', 0)

    expect(screen.getByRole('status', { name: '読み込み中' })).toBeInTheDocument()
  })

  it('失敗したら「再試行」を出し、押すと onRetry', async () => {
    const onRetry = vi.fn()
    renderStatus('error', 5, { onRetry })

    expect(screen.getByRole('alert')).toHaveTextContent('読み込めませんでした')
    await userEvent.click(screen.getByRole('button', { name: '再試行' }))
    expect(onRetry).toHaveBeenCalledTimes(1)
  })

  it('0 件なら空のメッセージとボタンを出す', () => {
    renderStatus('done', 0, { emptyAction: <button>ユーザーを探す</button> })

    expect(screen.getByText('まだ投稿がありません')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'ユーザーを探す' })).toBeInTheDocument()
  })

  it.each([
    [20, false],
    [21, true],
  ])('末尾まで読んで %i 件なら「これ以上はありません」を出す=%s（1 ページで終わるときは出さない）', (count, shown) => {
    renderStatus('done', count)

    expect(!!screen.queryByText('これ以上はありません')).toBe(shown)
    expect(screen.queryByText('まだ投稿がありません')).not.toBeInTheDocument()
  })
})

describe('InfiniteScrollSentinel（無限スクロールの目印）', () => {
  it('画面の下端から 200px 以内に入ったら onReach. 見えていない通知では呼ばない', () => {
    const onReach = vi.fn()
    render(<InfiniteScrollSentinel onReach={onReach} itemCount={20} />)

    expect(activeObservers()[0].options).toEqual({ rootMargin: '200px' })
    triggerIntersection(false)
    expect(onReach).not.toHaveBeenCalled()
    triggerIntersection(true)
    expect(onReach).toHaveBeenCalledTimes(1)
  })

  it('件数が変わったら監視し直す（読み込み後も目印が見えたままなら続けて読み込むため）', () => {
    const { rerender } = render(<InfiniteScrollSentinel onReach={() => {}} itemCount={20} />)
    const first = activeObservers()[0]

    rerender(<InfiniteScrollSentinel onReach={() => {}} itemCount={40} />)

    expect(activeObservers()).toHaveLength(1)
    expect(activeObservers()[0]).not.toBe(first)
  })

  it('画面を離れたら監視をやめる', () => {
    const { unmount } = render(<InfiniteScrollSentinel onReach={() => {}} itemCount={20} />)

    unmount()

    expect(activeObservers()).toHaveLength(0)
  })
})

describe('Avatar（アイコン）', () => {
  it('画像があれば画像を表示する', () => {
    render(<Avatar user={userFactory({ avatarUrl: 'https://img/a' })} size="xl" />)

    const img = screen.getByRole('img', { name: 'アリスのアイコン' })
    expect(img).toHaveAttribute('src', 'https://img/a')
    expect(img).toHaveClass('avatar', 'xl')
  })

  it('画像がなければ表示名の頭文字と handle で決まる色を表示する', () => {
    render(<Avatar user={userFactory({ displayName: '  😀スマイル' })} />)

    const avatar = screen.getByRole('img', { name: '😀スマイルのアイコン' })
    expect(avatar).toHaveTextContent('😀')
    expect(avatar).toHaveClass('avatar', 'avatar-default')
    expect(avatar).not.toHaveClass('md')
    // 色は handle から決まる（jsdom は #rrggbb を rgb() に直すことがあるので両方の表記を許す）
    const [c1, c2] = avatarColors('alice')
    const style = avatar.getAttribute('style') ?? ''
    for (const hex of [c1, c2]) {
      const rgb = `rgb(${[1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16)).join(', ')})`
      expect(style.includes(hex) || style.includes(rgb)).toBe(true)
    }
  })

  it('表示名が空なら「?」', () => {
    render(<Avatar user={userFactory({ displayName: '' })} size="sm" />)

    expect(screen.getByRole('img')).toHaveTextContent('?')
  })
})

describe('FormField（入力項目）', () => {
  it('ラベル・補足・エラーを入力欄に関連付ける', () => {
    render(<FormField name="email" label="メールアドレス" hint="公開されません" error="形式が違います" value="" onChange={() => {}} />)

    const input = screen.getByLabelText('メールアドレス')
    expect(input).toHaveAttribute('aria-invalid', 'true')
    expect(input).toHaveAccessibleDescription('形式が違います 公開されません')
  })

  it('エラーがなければ aria-invalid を付けない', () => {
    render(<FormField name="email" label="メールアドレス" value="" onChange={() => {}} />)

    expect(screen.getByLabelText('メールアドレス')).not.toHaveAttribute('aria-invalid')
    expect(screen.getByLabelText('メールアドレス')).not.toHaveAttribute('aria-describedby')
  })

  it('max を指定すると文字数を表示し、超えたら赤字にする', () => {
    const { rerender } = render(
      <FormField name="bio" label="自己紹介" multiline max={3} value="😀😀😀" onChange={() => {}} />,
    )
    expect(screen.getByLabelText('自己紹介').tagName).toBe('TEXTAREA')
    expect(screen.getByText('3/3')).not.toHaveClass('over')

    rerender(<FormField name="bio" label="自己紹介" multiline max={3} value="😀😀😀😀" onChange={() => {}} />)
    expect(screen.getByText('4/3')).toHaveClass('over')
  })

  it('前置き（@）を表示できる', () => {
    render(<FormField name="handle" label="ID" prefix="@" value="" onChange={() => {}} />)

    expect(screen.getByText('@')).toHaveClass('input-prefix')
  })
})

describe('UserCard（ユーザーカード. S07・S08）', () => {
  it('表示名・@handle・自己紹介の抜粋（70 文字まで）・フォローボタンを表示する', () => {
    renderWithProviders(
      <UserCard user={userFactory({ handle: 'bob', displayName: 'ボブ', bio: 'あ'.repeat(71) })} onChange={() => {}} />,
    )

    expect(screen.getByRole('link', { name: 'ボブ' })).toHaveAttribute('href', '/users/bob')
    expect(screen.getByText('@bob')).toBeInTheDocument()
    expect(screen.getByText(`${'あ'.repeat(70)}…`)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'ボブをフォロー' })).toBeInTheDocument()
  })

  it('自己紹介が 70 文字ちょうどなら省略しない. なければ表示しない', () => {
    const { unmount } = renderWithProviders(
      <UserCard user={userFactory({ bio: 'あ'.repeat(70) })} onChange={() => {}} />,
    )
    expect(screen.getByText('あ'.repeat(70))).toBeInTheDocument()
    unmount()

    const { container } = renderWithProviders(<UserCard user={userFactory({ bio: null })} onChange={() => {}} />)
    expect(container.querySelector('.bio-excerpt')).toBeNull()
  })

  it('カードを押すとプロフィールへ移る. 文字を選択しているときは移らない', async () => {
    const { user } = renderWithProviders(<UserCard user={userFactory({ handle: 'bob' })} onChange={() => {}} />)
    vi.spyOn(window, 'getSelection').mockReturnValueOnce({ toString: () => 'ボブ' })

    await user.click(screen.getByText('@bob'))
    expect(currentPath(screen)).toBe('/')

    await user.click(screen.getByText('@bob'))
    expect(currentPath(screen)).toBe('/users/bob')
  })
})

describe('PageHead（戻るボタン付きの見出し）', () => {
  it('見出しと補足を表示する', () => {
    renderWithProviders(<PageHead title="ボブ" sub="@bob" />)

    expect(screen.getByRole('heading', { name: 'ボブ' })).toBeInTheDocument()
    expect(screen.getByText('@bob')).toBeInTheDocument()
  })

  it('履歴があれば 1 つ前へ戻る', async () => {
    const { user } = renderWithProviders(<PageHead title="投稿" />, { route: ['/search', '/posts/1'] })

    await user.click(screen.getByRole('button', { name: '戻る' }))

    expect(currentPath(screen)).toBe('/search')
  })

  it('URL を直接開いたとき（履歴なし）は fallback へ移る', async () => {
    const { user } = renderWithProviders(<PageHead title="投稿" fallback="/users/me" />, { route: '/posts/1' })

    await user.click(screen.getByRole('button', { name: '戻る' }))

    expect(currentPath(screen)).toBe('/users/me')
  })
})

describe('表示だけの部品', () => {
  it('Loading・LoadError・AuthLayout', async () => {
    const onRetry = vi.fn()
    render(
      <>
        <Loading />
        <LoadError onRetry={onRetry} />
        <AuthLayout title="ログイン" tagline="キャッチコピー" footer="フッター">
          <p>中身</p>
        </AuthLayout>
      </>,
    )

    expect(screen.getByRole('status')).toHaveTextContent('読み込み中…')
    await userEvent.click(screen.getByRole('button', { name: '再試行' }))
    expect(onRetry).toHaveBeenCalledTimes(1)
    expect(screen.getByRole('heading', { name: 'ログイン' })).toBeInTheDocument()
    expect(screen.getByText('キャッチコピー')).toBeInTheDocument()
    expect(screen.getByText('フッター')).toBeInTheDocument()
  })

  it('AuthLayout はキャッチコピー・フッターを省略できる', () => {
    const { container } = render(<AuthLayout title="登録">中身</AuthLayout>)

    expect(container.querySelector('.tagline')).toBeNull()
    expect(container.querySelector('.auth-switch')).toBeNull()
  })
})
