/**
 * IntersectionObserver（無限スクロールの目印）の代わり. jsdom には画面の表示領域がないため、
 * テストから「目印が見えた」ことを triggerIntersection で知らせる.
 */
const observers = new Set()

class FakeIntersectionObserver {
  constructor(callback, options) {
    this.callback = callback
    this.options = options
    this.targets = []
    observers.add(this)
  }

  observe(target) {
    this.targets.push(target)
  }

  unobserve() {}

  disconnect() {
    observers.delete(this)
  }

  takeRecords() {
    return []
  }
}

export function installIntersectionObserver() {
  observers.clear()
  window.IntersectionObserver = FakeIntersectionObserver
}

/** 監視中のすべての目印に交差状態を通知する. */
export function triggerIntersection(isIntersecting = true) {
  for (const observer of [...observers]) {
    observer.callback(observer.targets.map((target) => ({ target, isIntersecting })))
  }
}

/** 監視中の IntersectionObserver（rootMargin などの確認用）. */
export const activeObservers = () => [...observers]
