import { api } from './client.js'

/** 新規登録（F01）. 成功するとログイン Cookie が発行され、自分の情報が返る. */
export const signup = (data) => api.post('/auth/signup', data).then((r) => r.data)

/** ログイン（F02）. */
export const login = (data) => api.post('/auth/login', data).then((r) => r.data)

/** ログアウト（F02）. リフレッシュトークンが失効し、Cookie が消える. */
// 強制ログアウト対策でサーバーは JSON 限定にしているので、空のボディ {} を JSON で送る
export const logout = () => api.post('/auth/logout', {})

/** ログイン中の自分の情報. 未ログインなら 401（再発行も失敗したとき）. */
export const fetchMe = () => api.get('/auth/me').then((r) => r.data)
