/** 検索語の正規化（F15. API と同じ）: 前後の空白を除き、先頭の @ を 1 つ取り除く. */
export const normalizeQuery = (value) => value.trim().replace(/^@/, '').trim()
