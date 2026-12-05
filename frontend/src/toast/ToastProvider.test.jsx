import { act, renderHook, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import ToastProvider from './ToastProvider.jsx'
import { useToast } from './useToast.js'

let showToast
let view

/** トースト: 追加 → 次のフレームで表示（show） → 3.2 秒後に消え始める → 0.3 秒後に取り除く. */
describe('ToastProvider（トースト）', () => {
  beforeEach(() => {
    vi.useFakeTimers({
      toFake: ['setTimeout', 'clearTimeout', 'requestAnimationFrame', 'cancelAnimationFrame', 'Date'],
    })
    view = renderHook(() => useToast(), { wrapper: ToastProvider })
    showToast = view.result.current
  })

  it('通常のお知らせは role=status、エラーは role=alert で読み上げる', () => {
    act(() => {
      showToast('保存しました')
      showToast('失敗しました', 'error')
    })

    expect(screen.getByRole('status')).toHaveTextContent('保存しました')
    expect(screen.getByRole('alert')).toHaveTextContent('失敗しました')
    expect(screen.getByRole('alert')).toHaveClass('toast', 'error')
  })

  it('3.2 秒表示してから 0.3 秒かけて消え、取り除かれる', async () => {
    const start = Date.now()
    act(() => showToast('保存しました'))
    const toast = screen.getByRole('status')
    expect(toast).not.toHaveClass('show')

    await act(async () => vi.advanceTimersToNextFrame())
    expect(toast).toHaveClass('show')

    await act(async () => vi.advanceTimersByTime(start + 3199 - Date.now()))
    expect(toast).toHaveClass('show')
    await act(async () => vi.advanceTimersByTime(1))
    expect(toast).not.toHaveClass('show')
    expect(screen.getByRole('status')).toBeInTheDocument()

    await act(async () => vi.advanceTimersByTime(300))
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })

  it('複数のトーストは積み重ねて表示し、それぞれの時間で消える', async () => {
    act(() => showToast('1 つ目'))
    await act(async () => vi.advanceTimersByTime(1000))
    act(() => showToast('2 つ目'))

    expect(screen.getAllByRole('status')).toHaveLength(2)
    await act(async () => vi.advanceTimersByTime(2500))
    expect(screen.getAllByRole('status').map((t) => t.textContent)).toEqual(['2 つ目'])
  })

  it('画面を閉じると表示中のトーストのタイマーを止める', () => {
    act(() => showToast('保存しました'))
    const clear = vi.spyOn(globalThis, 'clearTimeout')

    view.unmount()

    expect(clear).toHaveBeenCalledTimes(1)
    expect(() => vi.advanceTimersByTime(5000)).not.toThrow()
  })

  it('ToastProvider の外で useToast を使うとエラー', () => {
    vi.spyOn(console, 'error').mockImplementation(() => {})
    expect(() => renderHook(() => useToast())).toThrow('useToast は ToastProvider の中で使ってください')
  })
})
