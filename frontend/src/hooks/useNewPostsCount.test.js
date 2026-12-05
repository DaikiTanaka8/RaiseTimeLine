import { act, renderHook } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { countNewPosts } from '../api/postApi.js'
import { POLL_INTERVAL_MS, useNewPostsCount } from './useNewPostsCount.js'

vi.mock('../api/postApi.js', () => ({ countNewPosts: vi.fn() }))

/** ブラウザのタブが裏にあるか（document.hidden）を切り替える. */
let hidden = false
function setHidden(value) {
  hidden = value
  document.dispatchEvent(new Event('visibilitychange'))
}

/** タイマーを進め、その間の Promise の解決も反映する. */
const advance = (ms) => act(async () => vi.advanceTimersByTimeAsync(ms))

/** 新着件数の定期確認（F07）. 30 秒ごと・タブが裏にある間は確認しない・表に戻ったらすぐ確認する. */
describe('useNewPostsCount', () => {
  beforeEach(() => {
    vi.useFakeTimers()
    hidden = false
    Object.defineProperty(document, 'hidden', { configurable: true, get: () => hidden })
    countNewPosts.mockReset()
    countNewPosts.mockResolvedValue(3)
  })

  afterEach(() => {
    delete document.hidden
  })

  it('確認の間隔は 30 秒', () => {
    expect(POLL_INTERVAL_MS).toBe(30_000)
  })

  it('最初のページを読み込むまで（enabled=false）は確認しない', async () => {
    renderHook(() => useNewPostsCount('all', 'since', false))

    await advance(POLL_INTERVAL_MS * 3)

    expect(countNewPosts).not.toHaveBeenCalled()
  })

  it('30 秒たつまでは確認せず、30 秒ごとに tab と since で件数を確認する', async () => {
    const { result } = renderHook(() => useNewPostsCount('following', 'since', true))

    await advance(POLL_INTERVAL_MS - 1)
    expect(countNewPosts).not.toHaveBeenCalled()
    expect(result.current).toBe(0)

    await advance(1)
    expect(countNewPosts).toHaveBeenCalledWith('following', 'since', expect.any(AbortSignal))
    expect(result.current).toBe(3)

    countNewPosts.mockResolvedValue(5)
    await advance(POLL_INTERVAL_MS)
    expect(countNewPosts).toHaveBeenCalledTimes(2)
    expect(result.current).toBe(5)
  })

  it('タブが裏にある間は確認しない', async () => {
    renderHook(() => useNewPostsCount('all', null, true))
    setHidden(true)

    await advance(POLL_INTERVAL_MS * 2)

    expect(countNewPosts).not.toHaveBeenCalled()
  })

  it('タブが表に戻ったらすぐに確認する', async () => {
    const { result } = renderHook(() => useNewPostsCount('all', null, true))
    setHidden(true)

    await act(async () => setHidden(false))

    expect(countNewPosts).toHaveBeenCalledTimes(1)
    expect(result.current).toBe(3)
  })

  it('前の確認の応答待ちの間は、次の確認をしない', async () => {
    let resolve
    countNewPosts.mockImplementation(() => new Promise((r) => (resolve = r)))
    renderHook(() => useNewPostsCount('all', null, true))

    await advance(POLL_INTERVAL_MS)
    await advance(POLL_INTERVAL_MS)
    expect(countNewPosts).toHaveBeenCalledTimes(1)

    await act(async () => resolve(1))
    await advance(POLL_INTERVAL_MS)
    expect(countNewPosts).toHaveBeenCalledTimes(2)
  })

  it('失敗しても何も表示せず（件数はそのまま）、次の確認で取り直す', async () => {
    countNewPosts.mockRejectedValueOnce(new Error('network')).mockResolvedValueOnce(4)
    const { result } = renderHook(() => useNewPostsCount('all', null, true))

    await advance(POLL_INTERVAL_MS)
    expect(result.current).toBe(0)

    await advance(POLL_INTERVAL_MS)
    expect(result.current).toBe(4)
  })

  it('画面を離れたら確認をやめ、応答待ちのリクエストも中断する', async () => {
    countNewPosts.mockImplementation(() => new Promise(() => {}))
    const { unmount } = renderHook(() => useNewPostsCount('all', null, true))
    await advance(POLL_INTERVAL_MS)
    const signal = countNewPosts.mock.calls[0][2]

    unmount()
    await advance(POLL_INTERVAL_MS * 3)

    expect(signal.aborted).toBe(true)
    expect(countNewPosts).toHaveBeenCalledTimes(1)
  })
})
