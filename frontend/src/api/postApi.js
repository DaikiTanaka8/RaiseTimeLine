import { api } from './client.js'

/**
 * タイムライン（F07）の 1 ページ（20 件）.
 * @returns {Promise<{ items: object[], nextCursor: string|null, newestCursor: string|null }>}
 */
export const fetchTimeline = (tab, cursor, signal) =>
  api
    .get('/posts', { params: { tab, ...(cursor ? { cursor } : {}) }, signal })
    .then((r) => r.data)

/**
 * since（タイムラインの newestCursor）より新しい、自分以外の投稿の件数（最大 100）.
 * @returns {Promise<number>}
 */
export const countNewPosts = (tab, since, signal) =>
  api
    .get('/posts/new-count', { params: { tab, ...(since ? { since } : {}) }, signal })
    .then((r) => r.data.count)

/**
 * 投稿作成（F05）. imageKeys は POST /images（purpose=post）で受け取ったキー（0〜4 件. 配列の順が表示順）.
 */
export const createPost = ({ body, imageKeys = [] }) =>
  api.post('/posts', { body, imageKeys }).then((r) => r.data)

/** 投稿詳細（F08）. 存在しなければ 404. */
export const fetchPost = (id, signal) => api.get(`/posts/${id}`, { signal }).then((r) => r.data)

/**
 * いいね（F11）. いいね済みでも成功する（冪等）. サーバーは JSON 限定なので空のボディ {} を送る.
 * @returns {Promise<{ likeCount: number, likedByMe: boolean }>}
 */
export const likePost = (id) => api.post(`/posts/${id}/like`, {}).then((r) => r.data)

/** いいね解除（F11）. 未いいねでも成功する（冪等）. */
export const unlikePost = (id) => api.delete(`/posts/${id}/like`).then((r) => r.data)

/** 投稿編集（F06。本人のみ・本文のみ）. 更新後の投稿を返す. */
export const updatePost = (id, body) => api.put(`/posts/${id}`, { body }).then((r) => r.data)

/** 投稿削除（F06。本人のみ）. 画像・コメント・いいねも削除される. */
export const deletePost = (id) => api.delete(`/posts/${id}`)
