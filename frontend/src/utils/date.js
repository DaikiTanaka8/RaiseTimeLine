/** 日時の表示. API は UTC（ISO 8601）で返し、画面ではブラウザのタイムゾーンで表示する（R13）. */

const pad = (n) => String(n).padStart(2, '0')

/** 例: 2026/11/24 21:00. withSeconds なら 2026/11/24 21:00:05（投稿詳細. F08）. */
export function formatAbsolute(iso, withSeconds = false) {
  const d = new Date(iso)
  const time = `${pad(d.getHours())}:${pad(d.getMinutes())}${withSeconds ? `:${pad(d.getSeconds())}` : ''}`
  return `${d.getFullYear()}/${pad(d.getMonth() + 1)}/${pad(d.getDate())} ${time}`
}

/** 例: たった今 / 5分前 / 3時間前 / 2日前 / 11月24日 / 2025年11月24日. */
export function formatRelative(iso, now = Date.now()) {
  const d = new Date(iso)
  const sec = (now - d.getTime()) / 1000
  if (sec < 60) return 'たった今'
  if (sec < 3600) return `${Math.floor(sec / 60)}分前`
  if (sec < 86400) return `${Math.floor(sec / 3600)}時間前`
  if (sec < 86400 * 7) return `${Math.floor(sec / 86400)}日前`
  return d.getFullYear() === new Date(now).getFullYear()
    ? `${d.getMonth() + 1}月${d.getDate()}日`
    : `${d.getFullYear()}年${d.getMonth() + 1}月${d.getDate()}日`
}

/** 例: 2026年11月24日（プロフィールの登録日. F03）. */
export function formatDate(iso) {
  const d = new Date(iso)
  return `${d.getFullYear()}年${d.getMonth() + 1}月${d.getDate()}日`
}
