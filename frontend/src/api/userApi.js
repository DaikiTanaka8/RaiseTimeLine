import { api } from './client.js'

/** handle は英数字と _ だけだが、念のため URL 用にエンコードする. */
const path = (handle) => `/users/${encodeURIComponent(handle)}`

/**
 * プロフィール（F03）. 存在しなければ 404. email は含まない.
 * @returns {Promise<{ handle, displayName, bio, avatarUrl, followingCount, followerCount, followedByMe, createdAt }>}
 */
export const fetchUser = (handle, signal) => api.get(path(handle), { signal }).then((r) => r.data)

/**
 * そのユーザーの投稿一覧（F03. 新しい順に 20 件）.
 * @returns {Promise<{ items: object[], nextCursor: string|null }>}
 */
export const fetchUserPosts = (handle, cursor, signal) =>
  api
    .get(`${path(handle)}/posts`, { params: cursor ? { cursor } : {}, signal })
    .then((r) => r.data)

/** フォロー中一覧（F14. フォロー日時の新しい順に 20 件）. */
export const fetchFollowing = (handle, cursor, signal) =>
  api
    .get(`${path(handle)}/following`, { params: cursor ? { cursor } : {}, signal })
    .then((r) => r.data)

/** フォロワー一覧（F14. フォロー日時の新しい順に 20 件）. */
export const fetchFollowers = (handle, cursor, signal) =>
  api
    .get(`${path(handle)}/followers`, { params: cursor ? { cursor } : {}, signal })
    .then((r) => r.data)

/**
 * 自分のプロフィールを更新する（F04）.
 *
 * @param avatarKey POST /images（purpose=avatar）で受け取ったキー. 省略（undefined）ならアイコンを変えない
 * @param removeAvatar true なら既定のアイコンに戻す
 */
export const updateMe = ({ displayName, bio, avatarKey, removeAvatar = false }) =>
  api.put('/users/me', { displayName, bio, avatarKey, removeAvatar }).then((r) => r.data)

/**
 * フォロー（F13）. フォロー済みでも成功する（冪等）. サーバーは JSON 限定なので空のボディ {} を送る.
 * @returns {Promise<{ followedByMe: boolean, followerCount: number }>}
 */
export const followUser = (handle) => api.post(`${path(handle)}/follow`, {}).then((r) => r.data)

/** フォロー解除（F13）. 未フォローでも成功する（冪等）. */
export const unfollowUser = (handle) => api.delete(`${path(handle)}/follow`).then((r) => r.data)
