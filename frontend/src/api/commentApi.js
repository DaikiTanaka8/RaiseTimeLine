import { api } from './client.js'

/**
 * 投稿のコメント一覧（古い順に 20 件）.
 * @returns {Promise<{ items: object[], nextCursor: string|null }>}
 */
export const fetchComments = (postId, cursor, signal) =>
  api
    .get(`/posts/${postId}/comments`, { params: cursor ? { cursor } : {}, signal })
    .then((r) => r.data)

/** コメント投稿（F09）. コメントした人はサーバーがログイン情報から決める. */
export const createComment = (postId, body) =>
  api.post(`/posts/${postId}/comments`, { body }).then((r) => r.data)

/** コメント編集（F10。本人のみ）. */
export const updateComment = (id, body) => api.put(`/comments/${id}`, { body }).then((r) => r.data)

/** コメント削除（F10。本人のみ）. */
export const deleteComment = (id) => api.delete(`/comments/${id}`)
