import { request } from '@/api/request'

/**
 * 认证接口封装（04 §4.1 P-A01~P-A08）。
 * P-A05/P-A06（找回密码）待后续轮次接入。
 */

export interface SmsCodeRequest {
  mobile: string
  type: 'register' | 'login' | 'reset'
}

export interface SmsCodeResponse {
  expireSeconds: number
  /** 仅 dev profile 返回验证码明文，生产恒为 null（04 §7.17） */
  devCode: string | null
}

export interface PasswordLoginRequest {
  /** 手机号或邮箱 */
  account: string
  password: string
}

export interface RegisterRequest {
  mobile: string
  code: string
  password: string
}

export interface TokenPair {
  accessToken: string
  refreshToken: string
  accessExpiresIn: number
  refreshExpiresIn: number
}

/** P-A01 发送验证码（公开；dev 响应含 devCode 明文用于回显） */
export const sendSmsCode = (data: SmsCodeRequest) =>
  request.post<SmsCodeResponse>('/auth/sms-code', data)

/** P-A02 注册（公开）：成功即返回双令牌（自动登录） */
export const register = (data: RegisterRequest) =>
  request.post<TokenPair>('/auth/register', data)

/** P-A03 密码登录（公开） */
export const loginByPassword = (data: PasswordLoginRequest) =>
  request.post<TokenPair>('/auth/login/password', data)

/** P-A04 验证码登录（公开） */
export const loginBySms = (data: { mobile: string; code: string }) =>
  request.post<TokenPair>('/auth/login/sms', data)

/** P-A07 刷新令牌（携带 X-Refresh-Token 头，见 04 §2.2；静默续期在 request 拦截器内完成） */
export const refreshToken = (refreshToken: string) =>
  request.post<TokenPair>('/auth/refresh', undefined, {
    headers: { 'X-Refresh-Token': refreshToken },
  })

/** P-A08 登出（按 jti 拉黑，幂等） */
export const logout = () => request.post<void>('/auth/logout')
