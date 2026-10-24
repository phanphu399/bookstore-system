import { useContext } from 'react'
import { ToastContext } from '@/app/context/toast-context.ts'

export function useToast() {
  const ctx = useContext(ToastContext)
  if (!ctx) {
    throw new Error('useToast phải được dùng trong <ToastProvider>')
  }
  return ctx
}
