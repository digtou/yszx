import { request } from '@/api/request'
import type { AdminProfile } from '@/stores/user'

/**
 * 后台认证接口（04 §5.1 A-A01~A-A04）。
 */
export interface AdminLoginRequest {
  /** 管理员账号：用户名或手机号（Q4 定稿） */
  account: string
  password: string
}

export interface AdminTokenPair {
  accessToken: string
  refreshToken: string
  accessExpiresIn: number
  refreshExpiresIn: number
}

/** 后台登录（公开） */
export const login = (data: AdminLoginRequest) =>
  request.post<AdminTokenPair>('/auth/login', data)

/** 刷新令牌 */
export const refreshToken = (refreshToken: string) =>
  request.post<AdminTokenPair>('/auth/refresh', undefined, {
    headers: { 'X-Refresh-Token': refreshToken },
  })

/** 登出 */
export const logout = () => request.post<void>('/auth/logout')

/** 当前管理员信息 + 权限码（登录后回填权限上下文，04 X1） */
export const getProfile = () => request.get<AdminProfile>('/auth/profile')
