/** handle が同じユーザーか. handle は大文字小文字を区別しない（R12）. */
export const isSameHandle = (a, b) => String(a).toLowerCase() === String(b).toLowerCase()

/** プロフィール画面（S05）の URL. */
export const profilePath = (handle) => `/users/${encodeURIComponent(handle)}`
