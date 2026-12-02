/**
 * 学员端令牌存储（04 §7.17 ⑤：「记住我」勾选落 localStorage，不勾选落 sessionStorage）。
 */
const ACCESS_KEY = 'yszx_portal_access'
const REFRESH_KEY = 'yszx_portal_refresh'
const REMEMBER_KEY = 'yszx_portal_remember'

function storage(): Storage {
  return localStorage.getItem(REMEMBER_KEY) === '1' ? localStorage : sessionStorage
}

export function getAccessToken(): string | null {
  return storage().getItem(ACCESS_KEY)
}

export function getRefreshToken(): string | null {
  return storage().getItem(REFRESH_KEY)
}

/** 是否处于「记住我」会话（静默续期换发令牌时沿用原存储位置） */
export function isRemembered(): boolean {
  return localStorage.getItem(REMEMBER_KEY) === '1'
}

export function saveTokens(accessToken: string, refreshToken: string, remember: boolean): void {
  clearTokens()
  if (remember) {
    localStorage.setItem(REMEMBER_KEY, '1')
  } else {
    sessionStorage.setItem(REMEMBER_KEY, '1')
  }
  storage().setItem(ACCESS_KEY, accessToken)
  storage().setItem(REFRESH_KEY, refreshToken)
}

export function clearTokens(): void {
  localStorage.removeItem(ACCESS_KEY)
  localStorage.removeItem(REFRESH_KEY)
  localStorage.removeItem(REMEMBER_KEY)
  sessionStorage.removeItem(ACCESS_KEY)
  sessionStorage.removeItem(REFRESH_KEY)
  sessionStorage.removeItem(REMEMBER_KEY)
}
