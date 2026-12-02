import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import axios from 'axios'
import { getProfile, type StudentProfile } from '@/api/modules/profile'
import { clearTokens, getAccessToken, getRefreshToken, saveTokens } from '@/utils/token'

/**
 * 学员登录态（02 §3.3：useUserStore 为登录态与个人信息单一来源）。
 *
 * 登出（P-A08）：先尽力通知后端按 jti 拉黑令牌（原生 axios 静默，失败不打扰用户，
 * 后端幂等），再清本地登录态——本地退出不依赖网络。
 */
export const useUserStore = defineStore('user', () => {
  const profile = ref<StudentProfile | null>(null)
  const isLoggedIn = computed(() => getAccessToken() !== null)

  /** 登录/注册成功后由页面调用（记住我 → localStorage，见 utils/token） */
  function setSession(accessToken: string, refreshToken: string, remember: boolean): void {
    saveTokens(accessToken, refreshToken, remember)
  }

  /** P-M01 拉取个人信息（登录态页面挂载时调用） */
  async function fetchProfile(): Promise<StudentProfile> {
    const data = await getProfile()
    profile.value = data
    return data
  }

  /** P-A08 登出：后端拉黑 + 本地清理（同步完成，不阻塞跳转） */
  function logout(): void {
    const accessToken = getAccessToken()
    const refreshToken = getRefreshToken()
    axios
      .post('/api/portal/v1/auth/logout', undefined, {
        headers: {
          ...(accessToken ? { Authorization: `Bearer ${accessToken}` } : {}),
          ...(refreshToken ? { 'X-Refresh-Token': refreshToken } : {}),
        },
        validateStatus: () => true,
      })
      .catch(() => {
        // 网络异常也不影响本地登出
      })
    clearTokens()
    profile.value = null
  }

  return { profile, isLoggedIn, setSession, fetchProfile, logout }
})
