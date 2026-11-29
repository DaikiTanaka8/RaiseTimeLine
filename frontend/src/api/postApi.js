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

/** 投稿作成（F05）. 画像（imageKeys）は F12 で対応する. */
export const createPost = ({ body }) => api.post('/posts', { body }).then((r) => r.data)
