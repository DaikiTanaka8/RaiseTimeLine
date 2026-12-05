// すべてのテストの前に読み込む共通設定（vitest.config.js の setupFiles）
import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterAll, afterEach, beforeAll, beforeEach, vi } from 'vitest'
import { installIntersectionObserver } from './intersection.js'
import { server } from './server.js'

// API は MSW で模擬する. ハンドラーを用意していないリクエストはテストの失敗にする（呼ぶはずのない API の検出）
beforeAll(() => server.listen({ onUnhandledRequest: 'error' }))
afterAll(() => server.close())

beforeEach(() => {
  installIntersectionObserver()
  // jsdom にない機能を置き換える
  let nextUrl = 0
  URL.createObjectURL = vi.fn(() => `blob:preview-${++nextUrl}`)
  URL.revokeObjectURL = vi.fn()
  window.scrollTo = vi.fn()
})

afterEach(() => {
  cleanup()
  server.resetHandlers()
  vi.useRealTimers()
  vi.restoreAllMocks()
})
