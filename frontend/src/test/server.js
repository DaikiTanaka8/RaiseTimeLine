import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'

/**
 * API の模擬サーバー（MSW）. 既定のハンドラーは持たず、各テストで server.use(...) で応答を決める.
 * パスは axios の baseURL（/api）を含めて書く（例: '/api/posts'）.
 */
export const server = setupServer()

export { http, HttpResponse }

/** 共通のエラー形式（docs/機能要件.md 4 章）の応答. */
export function errorResponse(status, code, message = 'エラー', fieldErrors = []) {
  return HttpResponse.json({ code, message, fieldErrors }, { status })
}

/** 項目エラー（400 VALIDATION_ERROR）の応答. */
export const fieldError = (field, message) =>
  errorResponse(400, 'VALIDATION_ERROR', '入力内容を確認してください', [{ field, message }])

/**
 * 受け取ったリクエストを記録する. ハンドラーの中で record(request) を呼び、後から requests で確かめる.
 * @returns {{ requests: { method: string, url: URL, body: unknown }[], record: (request: Request) => Promise<void> }}
 */
export function recorder() {
  const requests = []
  return {
    requests,
    async record(request) {
      const text = await request.clone().text()
      let body = text
      try {
        body = text ? JSON.parse(text) : null
      } catch {
        // JSON 以外（multipart など）はそのまま
      }
      requests.push({ method: request.method, url: new URL(request.url), body, headers: request.headers })
    },
  }
}
