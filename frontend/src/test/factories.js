/** テストデータ（API の応答と同じ形. docs/API設計.md の User・Post・Comment）. */

export function user(overrides = {}) {
  return {
    handle: 'alice',
    displayName: 'アリス',
    bio: null,
    avatarUrl: null,
    followingCount: 0,
    followerCount: 0,
    followedByMe: false,
    createdAt: '2026-11-01T03:00:00Z',
    ...overrides,
  }
}

/** ログイン中の自分（GET /auth/me. 自分だけ email を含む）. */
export function me(overrides = {}) {
  return { ...user({ handle: 'me', displayName: 'わたし' }), email: 'me@example.com', ...overrides }
}

export function post(overrides = {}) {
  return {
    id: 1,
    body: '本文',
    images: [],
    author: { handle: 'alice', displayName: 'アリス', avatarUrl: null },
    createdAt: '2026-11-01T03:00:00Z',
    edited: false,
    likeCount: 0,
    commentCount: 0,
    likedByMe: false,
    ...overrides,
  }
}

export function comment(overrides = {}) {
  return {
    id: 1,
    body: 'コメント',
    author: { handle: 'bob', displayName: 'ボブ', avatarUrl: null },
    createdAt: '2026-11-01T03:00:00Z',
    edited: false,
    ...overrides,
  }
}

/** id が from から始まる投稿を count 件. */
export const posts = (count, from = 1) =>
  Array.from({ length: count }, (_, i) => post({ id: from + i, body: `投稿${from + i}` }))

/** handle が user{n} のユーザーを count 件. */
export const users = (count, from = 1) =>
  Array.from({ length: count }, (_, i) =>
    user({ handle: `user${from + i}`, displayName: `ユーザー${from + i}` }),
  )

/** カーソル方式の一覧の応答. */
export const page = (items, nextCursor = null, extra = {}) => ({ items, nextCursor, ...extra })

/** 画像ファイル（size バイト）. */
export const imageFile = (name = 'a.png', type = 'image/png', size = 10) =>
  new File([new Uint8Array(size)], name, { type })
