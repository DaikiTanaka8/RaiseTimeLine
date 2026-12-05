import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import InlineEditor from './InlineEditor.jsx'

const textarea = () => screen.getByRole('textbox', { name: '本文を編集' })
const save = () => screen.getByRole('button', { name: /保存/ })

/** その場で本文を編集する欄（F06・F10）. */
describe('InlineEditor', () => {
  let onSave
  let onCancel

  beforeEach(() => {
    onSave = vi.fn().mockResolvedValue(undefined)
    onCancel = vi.fn()
  })

  const renderEditor = (props = {}) =>
    render(<InlineEditor initial="元の本文" max={10} onSave={onSave} onCancel={onCancel} {...props} />)

  it('元の本文を入れて開き、カーソルを末尾に置く', () => {
    renderEditor()

    expect(textarea()).toHaveValue('元の本文')
    expect(textarea()).toHaveFocus()
    expect(textarea().selectionStart).toBe(4)
  })

  it('上限ちょうどまで保存でき、超えると保存できない', async () => {
    renderEditor()
    await userEvent.clear(textarea())

    await userEvent.type(textarea(), 'a'.repeat(10))
    expect(save()).toBeEnabled()
    expect(screen.getByText('10/10')).not.toHaveClass('over')

    await userEvent.type(textarea(), 'b')
    expect(save()).toBeDisabled()
    expect(screen.getByText('11/10')).toHaveClass('over')
  })

  it.each([
    [false, true],
    [true, false],
  ])('空にしたとき allowEmpty=%s なら保存ボタンを押せない=%s（画像付きの投稿は本文を空にできる）', async (allowEmpty, disabled) => {
    renderEditor({ allowEmpty })

    await userEvent.clear(textarea())

    expect(save()).toHaveProperty('disabled', disabled)
  })

  it('保存ボタン・Ctrl+Enter で onSave に入力した本文を渡す', async () => {
    renderEditor()
    await userEvent.type(textarea(), '!')

    await userEvent.click(save())
    expect(onSave).toHaveBeenLastCalledWith('元の本文!')

    await userEvent.click(textarea())
    await userEvent.keyboard('{Control>}{Enter}{/Control}')
    await waitFor(() => expect(onSave).toHaveBeenCalledTimes(2))
  })

  it('Esc・キャンセルで onCancel を呼ぶ', async () => {
    renderEditor()

    await userEvent.keyboard('{Escape}')
    await userEvent.click(screen.getByRole('button', { name: 'キャンセル' }))

    expect(onCancel).toHaveBeenCalledTimes(2)
    expect(onSave).not.toHaveBeenCalled()
  })

  it('保存中は「保存中…」で、キャンセルも押せない', async () => {
    let resolve
    onSave.mockReturnValue(new Promise((r) => (resolve = r)))
    renderEditor()

    await userEvent.click(save())

    expect(save()).toHaveTextContent('保存中…')
    expect(save()).toBeDisabled()
    expect(screen.getByRole('button', { name: 'キャンセル' })).toBeDisabled()
    resolve()
    await waitFor(() => expect(save()).toHaveTextContent('保存'))
  })

  it('保存に失敗したら（onSave が reject）エラーを出して編集を続けられる. 入力するとエラーは消える', async () => {
    onSave.mockRejectedValue({
      response: { status: 400, data: { fieldErrors: [{ field: 'body', message: '280文字以内で入力してください' }] } },
    })
    renderEditor()

    await userEvent.click(save())

    expect(await screen.findByRole('alert')).toHaveTextContent('280文字以内で入力してください')
    expect(textarea()).toHaveAttribute('aria-invalid', 'true')
    await userEvent.type(textarea(), 'x')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('項目に紐づかないエラーは全体のメッセージを出す', async () => {
    onSave.mockRejectedValue(new Error('network'))
    renderEditor()

    await userEvent.click(save())

    expect(await screen.findByRole('alert')).toHaveTextContent('通信に失敗しました')
  })
})
