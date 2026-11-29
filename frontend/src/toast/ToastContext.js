import { createContext } from 'react'

/** トースト（画面下に数秒だけ出る通知）を出す関数 showToast(message, type) を配る. */
export const ToastContext = createContext(null)
