/**
 * API のエラー応答（docs/機能要件.md 4 章の共通形式）を、フォームに表示する形に変換する.
 *
 * @returns {{ fields: Record<string, string>, message: string }}
 *   fields は項目ごとのメッセージ。message は項目に紐づかないメッセージ（項目エラーがあるときは空）
 */
export function toFormErrors(error) {
  const body = error?.response?.data
  if (!error?.response) {
    return { fields: {}, message: '通信に失敗しました。時間をおいてもう一度お試しください' }
  }
  const fields = {}
  for (const { field, message } of body?.fieldErrors ?? []) {
    fields[field] = message
  }
  if (Object.keys(fields).length > 0) {
    return { fields, message: '' }
  }
  return { fields, message: body?.message ?? 'エラーが発生しました' }
}

/** HTTP ステータス（通信失敗なら undefined）. */
export const statusOf = (error) => error?.response?.status
