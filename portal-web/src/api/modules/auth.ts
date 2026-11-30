import { request } from '@/api/request'

/**
 * 认证接口封装（04 §4.1 P-A01~P-A08）。
 *
 * 骨架阶段仅声明契约，待 backend modules/auth 落地后联调。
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

export interface TokenPair {
  accessToken: string
  refreshToken: string
  accessExpiresIn: number
  refreshExpiresIn: number
}

/** 发送验证码（公开） */
export const sendSmsCode = (data: SmsCodeRequest) =>
  request.post<SmsCodeResponse>('/auth/sms-code', data)

/** 密码登录（公开） */
export const loginByPassword = (data: PasswordLoginRequest) =>
  request.post<TokenPair>('/auth/login/password', data)

/** 验证码登录（公开） */
export const loginBySms = (data: { mobile: string; code: string }) =>
  request.post<TokenPair>('/auth/login/sms', data)

/** 刷新令牌（携带 X-Refresh-Token 头，见 04 §2.2） */
export const refreshToken = (refreshToken: string) =>
  request.post<TokenPair>('/auth/refresh', undefined, {
    headers: { 'X-Refresh-Token': refreshToken },
  })

/** 登出 */
export const logout = () => request.post<void>('/auth/logout')
