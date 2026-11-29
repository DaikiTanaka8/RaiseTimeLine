import { useContext } from 'react'
import { ToastContext } from './ToastContext.js'

/**
 * トーストを出す関数を取り出す.
 * @returns {(message: string, type?: 'info'|'error') => void}
 */
export function useToast() {
  const showToast = useContext(ToastContext)
  if (!showToast) {
    throw new Error('useToast は ToastProvider の中で使ってください')
  }
  return showToast
}
