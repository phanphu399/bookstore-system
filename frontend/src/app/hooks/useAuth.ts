import { useContext } from 'react'
import { AuthContext } from '@/app/context/auth-context.ts'

/**
 * Truy cập auth state trong cây provider.
 */
export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) {
    throw new Error('useAuth phải được dùng trong <AuthProvider>')
  }
  return ctx
}