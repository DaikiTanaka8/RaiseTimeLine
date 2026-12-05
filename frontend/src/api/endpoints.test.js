import { beforeEach, describe, expect, it } from 'vitest'
import { http, HttpResponse, recorder, server } from '../test/server.js'
import { imageFile } from '../test/factories.js'
import * as authApi from './authApi.js'
import * as commentApi from './commentApi.js'
import { uploadImage } from './imageApi.js'
import * as postApi from './postApi.js'
import * as userApi from './userApi.js'

/**
 * API 呼び出し関数が docs/API設計.md のとおりのメソッド・パス・クエリ・ボディで送ること.
 * 応答は { echo: true } を返し、各関数が応答のどこを返すかも確かめる.
 */
describe('API 呼び出し', () => {
  let log

  beforeEach(() => {
    log = recorder()
    const respond = async ({ request }) => {
      await log.record(request)
      return HttpResponse.json({ echo: true, count: 7 })
    }
    server.use(
      http.get('/api/*', respond),
      http.post('/api/*', respond),
      http.put('/api/*', respond),
      http.delete('/api/*', respond),
    )
  })

  /** 最後のリクエスト（メソッド・パス・クエリ・ボディ）. */
  const last = () => {
    const { method, url, body, headers } = log.requests.at(-1)
    return { method, path: url.pathname, query: Object.fromEntries(url.searchParams), body, headers }
  }

  describe('認証（F01・F02）', () => {
    it('登録・ログインは入力をそのまま送り、応答の自分の情報を返す', async () => {
      const values = { email: 'a@example.com', password: 'password1' }
      await expect(authApi.signup(values)).resolves.toEqual({ echo: true, count: 7 })
      expect(last()).toMatchObject({ method: 'POST', path: '/api/auth/signup', body: values })

      await authApi.login(values)
      expect(last()).toMatchObject({ method: 'POST', path: '/api/auth/login', body: values })
    })

    it('ログアウトは空の JSON を送り、自分の情報は GET /auth/me', async () => {
      await authApi.logout()
      expect(last()).toMatchObject({ method: 'POST', path: '/api/auth/logout', body: {} })

      await authApi.fetchMe()
      expect(last()).toMatchObject({ method: 'GET', path: '/api/auth/me' })
    })
  })

  describe('投稿（F05〜F08・F11）', () => {
    it('タイムラインは tab を送り、カーソルがあるときだけ cursor を付ける', async () => {
      await postApi.fetchTimeline('all', null)
      expect(last()).toMatchObject({ method: 'GET', path: '/api/posts', query: { tab: 'all' } })

      await postApi.fetchTimeline('following', 'abc')
      expect(last().query).toEqual({ tab: 'following', cursor: 'abc' })
    })

    it('新着件数は since があるときだけ付け、件数（count）を返す', async () => {
      await expect(postApi.countNewPosts('all', null)).resolves.toBe(7)
      expect(last()).toMatchObject({ path: '/api/posts/new-count', query: { tab: 'all' } })

      await postApi.countNewPosts('all', 'xyz')
      expect(last().query).toEqual({ tab: 'all', since: 'xyz' })
    })

    it('投稿作成は画像を省略すると空の配列を送る', async () => {
      await postApi.createPost({ body: '本文' })
      expect(last()).toMatchObject({ method: 'POST', path: '/api/posts', body: { body: '本文', imageKeys: [] } })

      await postApi.createPost({ body: '', imageKeys: ['k1', 'k2'] })
      expect(last().body).toEqual({ body: '', imageKeys: ['k1', 'k2'] })
    })

    it('詳細・編集・削除・いいね・解除', async () => {
      await postApi.fetchPost(5)
      expect(last()).toMatchObject({ method: 'GET', path: '/api/posts/5' })
      await postApi.updatePost(5, '新しい本文')
      expect(last()).toMatchObject({ method: 'PUT', path: '/api/posts/5', body: { body: '新しい本文' } })
      await postApi.deletePost(5)
      expect(last()).toMatchObject({ method: 'DELETE', path: '/api/posts/5' })
      await postApi.likePost(5)
      expect(last()).toMatchObject({ method: 'POST', path: '/api/posts/5/like', body: {} })
      await postApi.unlikePost(5)
      expect(last()).toMatchObject({ method: 'DELETE', path: '/api/posts/5/like' })
    })
  })

  describe('コメント（F08〜F10）', () => {
    it('一覧・投稿・編集・削除', async () => {
      await commentApi.fetchComments(3, null)
      expect(last()).toMatchObject({ method: 'GET', path: '/api/posts/3/comments', query: {} })
      await commentApi.fetchComments(3, 'c1')
      expect(last().query).toEqual({ cursor: 'c1' })
      await commentApi.createComment(3, 'こんにちは')
      expect(last()).toMatchObject({ method: 'POST', path: '/api/posts/3/comments', body: { body: 'こんにちは' } })
      await commentApi.updateComment(9, '直した')
      expect(last()).toMatchObject({ method: 'PUT', path: '/api/comments/9', body: { body: '直した' } })
      await commentApi.deleteComment(9)
      expect(last()).toMatchObject({ method: 'DELETE', path: '/api/comments/9' })
    })
  })

  describe('ユーザー（F03・F04・F13〜F15）', () => {
    it('handle は URL 用にエンコードする', async () => {
      await userApi.fetchUser('a/b')
      expect(log.requests.at(-1).url.pathname).toBe('/api/users/a%2Fb')
    })

    it('プロフィール・投稿一覧・フォロー中・フォロワー', async () => {
      await userApi.fetchUser('bob')
      expect(last()).toMatchObject({ method: 'GET', path: '/api/users/bob' })
      await userApi.fetchUserPosts('bob', null)
      expect(last()).toMatchObject({ path: '/api/users/bob/posts', query: {} })
      await userApi.fetchUserPosts('bob', 'p1')
      expect(last().query).toEqual({ cursor: 'p1' })
      await userApi.fetchFollowing('bob', null)
      expect(last()).toMatchObject({ path: '/api/users/bob/following', query: {} })
      await userApi.fetchFollowers('bob', 'f1')
      expect(last()).toMatchObject({ path: '/api/users/bob/followers', query: { cursor: 'f1' } })
    })

    it('検索は q とカーソルがあるときだけ付ける', async () => {
      await userApi.searchUsers('', null)
      expect(last()).toMatchObject({ path: '/api/users/search', query: {} })
      await userApi.searchUsers('tanaka', 'c')
      expect(last().query).toEqual({ q: 'tanaka', cursor: 'c' })
    })

    it('プロフィール更新は既定に戻すを省略すると false を送る', async () => {
      await userApi.updateMe({ displayName: '名前', bio: '' })
      expect(last()).toMatchObject({
        method: 'PUT',
        path: '/api/users/me',
        body: { displayName: '名前', bio: '', removeAvatar: false },
      })
      expect(last().body).not.toHaveProperty('avatarKey')
    })

    it('フォローは空の JSON、解除は DELETE', async () => {
      await userApi.followUser('bob')
      expect(last()).toMatchObject({ method: 'POST', path: '/api/users/bob/follow', body: {} })
      await userApi.unfollowUser('bob')
      expect(last()).toMatchObject({ method: 'DELETE', path: '/api/users/bob/follow' })
    })
  })

  describe('画像（F12）', () => {
    it('multipart でファイルと用途を送り、CSRF 対策のヘッダーを付ける', async () => {
      let raw = ''
      server.use(
        http.post('/api/images', async ({ request }) => {
          await log.record(request)
          raw = await request.clone().text()
          return HttpResponse.json({ imageKey: 'avatars/1/x.png', url: 'https://signed' })
        }),
      )

      await expect(uploadImage(imageFile('photo.png'), 'avatar')).resolves.toEqual({
        imageKey: 'avatars/1/x.png',
        url: 'https://signed',
      })
      expect(last().headers.get('x-requested-with')).toBe('XMLHttpRequest')
      expect(last().headers.get('content-type')).toContain('multipart/form-data')
      expect(raw).toContain('name="purpose"')
      expect(raw).toContain('avatar')
      expect(raw).toContain('filename="photo.png"')
    })
  })
})
