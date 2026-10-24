import { http } from '@/api/client.ts'
import type {
  AuthResponse,
  ForgotPasswordResponse,
  GoogleAuthUrlResponse,
  LoginRequest,
  RefreshRequest,
  RegisterRequest,
  RegisterResponse,
  ResetPasswordRequest,
  ResetPasswordResponse,
  ResendVerificationResponse,
  SendRegisterOtpResponse,
  VerifyEmailRequest,
  VerifyEmailResponse,
  UserResponse,
} from '@/types/auth.ts'

/** Auth endpoints (docs/07 §3). */
export const authApi = {
  async login(payload: LoginRequest): Promise<AuthResponse> {
    const { data } = await http.post<AuthResponse>('/auth/login', payload)
    return data
  },

  async register(payload: RegisterRequest): Promise<RegisterResponse> {
    const { data } = await http.post<RegisterResponse>('/auth/register', payload)
    return data
  },

  async sendRegisterOtp(email: string): Promise<SendRegisterOtpResponse> {
    const { data } = await http.post<SendRegisterOtpResponse>('/auth/send-register-otp', { email })
    return data
  },

  async forgotPassword(email: string): Promise<ForgotPasswordResponse> {
    const { data } = await http.post<ForgotPasswordResponse>('/auth/forgot-password', { email })
    return data
  },

  async resetPassword(payload: ResetPasswordRequest): Promise<ResetPasswordResponse> {
    const { data } = await http.post<ResetPasswordResponse>('/auth/reset-password', payload)
    return data
  },

  async verifyEmail(payload: VerifyEmailRequest): Promise<VerifyEmailResponse> {
    const { data } = await http.post<VerifyEmailResponse>('/auth/verify-email', payload)
    return data
  },

  async resendVerification(email: string): Promise<ResendVerificationResponse> {
    const { data } = await http.post<ResendVerificationResponse>('/auth/resend-verification', { email })
    return data
  },

  async refresh(payload: RefreshRequest): Promise<AuthResponse> {
    const { data } = await http.post<AuthResponse>('/auth/refresh', payload)
    return data
  },

  async logout(refreshToken: string): Promise<void> {
    await http.post('/auth/logout', { refreshToken })
  },

  async me(): Promise<UserResponse> {
    const { data } = await http.get<UserResponse>('/me')
    return data
  },

  async googleAuthUrl(): Promise<GoogleAuthUrlResponse> {
    const { data } = await http.get<GoogleAuthUrlResponse>('/auth/google/url')
    return data
  },
}
