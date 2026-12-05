import { act, renderHook, waitFor } from '@testing-library/react'
import { CanceledError } from 'axios'
import { describe, expect, it, vi } from 'vitest'
import { useCursorList } from './useCursorList.js'

/** 呼ばれるたびに、あらかじめ並べた結果を順に返す fetchPage. 関数（Promise を返す）なら呼んだ結果を返す. */
function pages(...results) {
  return vi.fn(() => {
    const next = results.shift()
    if (typeof next === 'function') return next()
    return next instanceof Error ? Promise.reject(next) : Promise.resolve(next)
  })
}

/** 外から解決できる Promise. */
function deferred() {
  let resolve
  let reject
  const promise = new Promise((res, rej) => {
    resolve = res
    reject = rej
  })
  return { promise, resolve, reject }
}

const item = (id) => ({ id })

/**
 * useCursorList（カーソル方式の一覧. R14）の状態遷移:
 *   loading → idle（続きあり） → loading → done（末尾）
 *   loading → error → retry → loading
 */
describe('useCursorList', () => {
  it('最初のページを読み込み、続きがあれば idle になる', async () => {
    const onFirstPage = vi.fn()
    const fetchPage = pages({ items: [item(1), item(2)], nextCursor: 'c1', newestCursor: 'n' })

    const { result } = renderHook(() => useCursorList(fetchPage, { onFirstPage }))

    expect(result.current.status).toBe('loading')
    await waitFor(() => expect(result.current.status).toBe('idle'))
    expect(result.current.items).toEqual([item(1), item(2)])
    expect(result.current.loadedFirstPage).toBe(true)
    expect(fetchPage).toHaveBeenCalledWith(null, expect.any(AbortSignal))
    expect(onFirstPage).toHaveBeenCalledWith(expect.objectContaining({ newestCursor: 'n' }))
  })

  it('続きがなければ done', async () => {
    const { result } = renderHook(() => useCursorList(pages({ items: [], nextCursor: null })))

    await waitFor(() => expect(result.current.status).toBe('done'))
    expect(result.current.items).toEqual([])
  })

  it('loadMore で続きを読み込み、重複した項目は除いて後ろにつなげる', async () => {
    const fetchPage = pages(
      { items: [item(1), item(2)], nextCursor: 'c1' },
      { items: [item(2), item(3)], nextCursor: null },
    )
    const { result } = renderHook(() => useCursorList(fetchPage))
    await waitFor(() => expect(result.current.status).toBe('idle'))

    act(() => result.current.loadMore())

    expect(result.current.status).toBe('loading')
    await waitFor(() => expect(result.current.status).toBe('done'))
    expect(fetchPage).toHaveBeenLastCalledWith('c1', expect.any(AbortSignal))
    expect(result.current.items).toEqual([item(1), item(2), item(3)])
  })

  it('keyOf を指定するとそのキーで重複を除く（ユーザーの一覧は handle）', async () => {
    const fetchPage = pages(
      { items: [{ handle: 'a' }], nextCursor: 'c1' },
      { items: [{ handle: 'a' }, { handle: 'b' }], nextCursor: null },
    )
    const { result } = renderHook(() => useCursorList(fetchPage, { keyOf: (u) => u.handle }))
    await waitFor(() => expect(result.current.status).toBe('idle'))

    act(() => result.current.loadMore())

    await waitFor(() => expect(result.current.items).toEqual([{ handle: 'a' }, { handle: 'b' }]))
  })

  it('読み込み中に loadMore を続けて呼んでも 1 回しか読み込まない（目印が何度も見えたとき）', async () => {
    const second = deferred()
    const fetchPage = pages({ items: [item(1)], nextCursor: 'c1' }, () => second.promise)
    const { result } = renderHook(() => useCursorList(fetchPage))
    await waitFor(() => expect(result.current.status).toBe('idle'))

    act(() => result.current.loadMore())
    act(() => result.current.loadMore())

    expect(fetchPage).toHaveBeenCalledTimes(2)
    await act(async () => second.resolve({ items: [item(2)], nextCursor: null }))
  })

  it('末尾まで読んだ後（done）の loadMore は何もしない', async () => {
    const fetchPage = pages({ items: [item(1)], nextCursor: null })
    const { result } = renderHook(() => useCursorList(fetchPage))
    await waitFor(() => expect(result.current.status).toBe('done'))

    act(() => result.current.loadMore())

    expect(fetchPage).toHaveBeenCalledTimes(1)
    expect(result.current.status).toBe('done')
  })

  it('最初のページで失敗したら error になり、retry で先頭から読み直す', async () => {
    const fetchPage = pages(new Error('500'), { items: [item(1)], nextCursor: null })
    const { result } = renderHook(() => useCursorList(fetchPage))
    await waitFor(() => expect(result.current.status).toBe('error'))
    expect(result.current.loadedFirstPage).toBe(false)

    act(() => result.current.retry())

    await waitFor(() => expect(result.current.status).toBe('done'))
    expect(fetchPage).toHaveBeenLastCalledWith(null, expect.any(AbortSignal))
    expect(result.current.items).toEqual([item(1)])
  })

  it('続きの読み込みで失敗したら、retry で同じカーソルから読み直し、読み込んだ項目は残す', async () => {
    const fetchPage = pages(
      { items: [item(1)], nextCursor: 'c1' },
      new Error('500'),
      { items: [item(2)], nextCursor: null },
    )
    const { result } = renderHook(() => useCursorList(fetchPage))
    await waitFor(() => expect(result.current.status).toBe('idle'))
    act(() => result.current.loadMore())
    await waitFor(() => expect(result.current.status).toBe('error'))

    act(() => result.current.retry())

    await waitFor(() => expect(result.current.status).toBe('done'))
    expect(fetchPage).toHaveBeenLastCalledWith('c1', expect.any(AbortSignal))
    expect(result.current.items).toEqual([item(1), item(2)])
  })

  it('画面を離れたら読み込みを中断し、中断によるエラーは無視する', async () => {
    const first = deferred()
    const fetchPage = pages(() => first.promise)
    const { result, unmount } = renderHook(() => useCursorList(fetchPage))
    const signal = fetchPage.mock.calls[0][1]

    unmount()
    expect(signal.aborted).toBe(true)
    await act(async () => first.reject(new CanceledError()))
    expect(result.current.status).toBe('loading')
  })

  it('setItems で一覧を書き換えられる（いいね数の反映など）', async () => {
    const { result } = renderHook(() => useCursorList(pages({ items: [item(1)], nextCursor: null })))
    await waitFor(() => expect(result.current.status).toBe('done'))

    act(() => result.current.setItems([item(9)]))

    expect(result.current.items).toEqual([item(9)])
  })
})
