import { createContext } from 'react'
import type { AuthResponse, UserResponse } from '@/types/auth.ts'

/** Phiên đăng nhập hiện tại (docs 12-security.md). */
export interface AuthContextValue {
  user: UserResponse | null
  isAuthenticated: boolean
  isAdmin: boolean
  isLoading: boolean
  signIn: (auth: AuthResponse) => void
  signOut: () => Promise<void>
  refreshUser: () => Promise<void>
}

export const AuthContext = createContext<AuthContextValue | null>(null)
