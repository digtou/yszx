/**
 * 管理端令牌存储（04 §4.1：记住登录状态默认勾选）。
 * 管理端统一使用 localStorage；登出清空。
 */
const ACCESS_KEY = 'yszx_admin_access'
const REFRESH_KEY = 'yszx_admin_refresh'

export function getAccessToken(): string | null {
  return localStorage.getItem(ACCESS_KEY)
}

export function getRefreshToken(): string | null {
  return localStorage.getItem(REFRESH_KEY)
}

export function saveTokens(accessToken: string, refreshToken: string): void {
  localStorage.setItem(ACCESS_KEY, accessToken)
  localStorage.setItem(REFRESH_KEY, refreshToken)
}

export function clearTokens(): void {
  localStorage.removeItem(ACCESS_KEY)
  localStorage.removeItem(REFRESH_KEY)
}
