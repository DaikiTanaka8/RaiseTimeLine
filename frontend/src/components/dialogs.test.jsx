import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import ConfirmDialog from './ConfirmDialog.jsx'
import ImageLightbox from './ImageLightbox.jsx'
import OwnerMenu from './OwnerMenu.jsx'
import PostImages from './PostImages.jsx'

describe('ConfirmDialog（確認ダイアログ）', () => {
  let onOk
  let onCancel

  beforeEach(() => {
    onOk = vi.fn()
    onCancel = vi.fn()
    render(<ConfirmDialog message="削除しますか？" okLabel="削除する" onOk={onOk} onCancel={onCancel} />)
  })

  it('メッセージを読み上げ対象の名前にし、開いたら OK ボタンにフォーカスする', () => {
    expect(screen.getByRole('alertdialog', { name: '削除しますか？' })).toHaveAttribute('aria-modal', 'true')
    expect(screen.getByRole('button', { name: '削除する' })).toHaveFocus()
  })

  it('OK で onOk', async () => {
    await userEvent.click(screen.getByRole('button', { name: '削除する' }))

    expect(onOk).toHaveBeenCalledTimes(1)
    expect(onCancel).not.toHaveBeenCalled()
  })

  it('キャンセル・Esc・背景のクリックで onCancel', async () => {
    await userEvent.click(screen.getByRole('button', { name: 'キャンセル' }))
    await userEvent.keyboard('{Escape}')
    await userEvent.click(document.querySelector('.modal-backdrop'))

    expect(onCancel).toHaveBeenCalledTimes(3)
  })

  it('ダイアログの中を押しても閉じない', async () => {
    await userEvent.click(screen.getByText('削除しますか？'))

    expect(onCancel).not.toHaveBeenCalled()
  })

  it('body の直下に表示する（カードのクリック処理の影響を受けない）', () => {
    expect(document.body.lastElementChild).toHaveClass('modal-backdrop')
  })
})

describe('OwnerMenu（本人用の [⋯] メニュー）', () => {
  let onEdit
  let onDelete

  beforeEach(() => {
    onEdit = vi.fn()
    onDelete = vi.fn()
    render(
      <div>
        <OwnerMenu onEdit={onEdit} onDelete={onDelete} />
        <p>外側</p>
      </div>,
    )
  })

  const menuButton = () => screen.getByRole('button', { name: 'メニュー' })

  it('押すと開き、もう一度押すと閉じる', async () => {
    expect(menuButton()).toHaveAttribute('aria-expanded', 'false')
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()

    await userEvent.click(menuButton())
    expect(menuButton()).toHaveAttribute('aria-expanded', 'true')
    expect(within(screen.getByRole('menu')).getAllByRole('menuitem').map((i) => i.textContent)).toEqual([
      '編集',
      '削除',
    ])

    await userEvent.click(menuButton())
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()
  })

  it('編集・削除を選ぶとメニューを閉じてそれぞれを呼ぶ', async () => {
    await userEvent.click(menuButton())
    await userEvent.click(screen.getByRole('menuitem', { name: '編集' }))
    expect(onEdit).toHaveBeenCalledTimes(1)
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()

    await userEvent.click(menuButton())
    await userEvent.click(screen.getByRole('menuitem', { name: '削除' }))
    expect(onDelete).toHaveBeenCalledTimes(1)
  })

  it('メニューの外を押す・Esc で閉じる', async () => {
    await userEvent.click(menuButton())
    await userEvent.click(screen.getByText('外側'))
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()

    await userEvent.click(menuButton())
    await userEvent.keyboard('{Escape}')
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()
  })
})

describe('ImageLightbox（画像の拡大表示）', () => {
  let onClose

  beforeEach(() => {
    onClose = vi.fn()
    render(<ImageLightbox src="https://img/1" onClose={onClose} />)
  })

  it('画像を表示し、閉じるボタンにフォーカスする', () => {
    expect(screen.getByRole('img', { name: '拡大画像' })).toHaveAttribute('src', 'https://img/1')
    expect(screen.getByRole('button', { name: '閉じる' })).toHaveFocus()
  })

  it('×・背景・Esc で閉じ、画像そのものを押しても閉じない', async () => {
    await userEvent.click(screen.getByRole('img', { name: '拡大画像' }))
    expect(onClose).not.toHaveBeenCalled()

    await userEvent.click(screen.getByRole('button', { name: '閉じる' }))
    await userEvent.click(screen.getByRole('dialog'))
    await userEvent.keyboard('{Escape}')
    expect(onClose).toHaveBeenCalledTimes(3)
  })
})

describe('PostImages（投稿の添付画像. F12）', () => {
  const images = (n) => Array.from({ length: n }, (_, i) => ({ url: `https://img/${i}`, sortOrder: i }))

  it('画像がなければ何も表示しない', () => {
    const { container } = render(<PostImages images={[]} />)

    expect(container).toBeEmptyDOMElement()
  })

  it.each([1, 2, 3, 4])('%i 枚なら枚数に合わせたグリッドで表示順に並べる', (n) => {
    const { container } = render(<PostImages images={images(n)} />)

    expect(container.querySelector('.img-grid')).toHaveClass(`n${n}`)
    expect(screen.getAllByRole('button').map((b) => b.getAttribute('aria-label'))).toEqual(
      Array.from({ length: n }, (_, i) => `画像 ${i + 1}/${n} を拡大`),
    )
  })

  it('押した画像を拡大表示し、閉じると元に戻る', async () => {
    render(<PostImages images={images(2)} />)

    await userEvent.click(screen.getByRole('button', { name: '画像 2/2 を拡大' }))
    expect(screen.getByRole('img', { name: '拡大画像' })).toHaveAttribute('src', 'https://img/1')

    await userEvent.keyboard('{Escape}')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })
})
