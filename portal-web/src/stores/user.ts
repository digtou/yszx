import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { request } from '@/api/request'
import { clearTokens, getAccessToken, saveTokens } from '@/utils/token'

/** P-M01 个人信息（骨架版：字段口径见 04 §4.8，待业务模块落地后补全） */
export interface StudentProfile {
  id: number
  nickname: string
  mobile: string
  avatar: string | null
}

/**
 * 学员登录态（02 §3.3：useUserStore 为登录态单一来源）。
 *
 * 骨架阶段仅提供状态结构与令牌存取；登录接口在 modules/auth 落地后接入。
 */
export const useUserStore = defineStore('user', () => {
  const profile = ref<StudentProfile | null>(null)
  const isLoggedIn = computed(() => getAccessToken() !== null)

  /** 登录成功后由页面调用（记住我 → localStorage，见 utils/token） */
  function setSession(accessToken: string, refreshToken: string, remember: boolean): void {
    saveTokens(accessToken, refreshToken, remember)
  }

  async function fetchProfile(): Promise<StudentProfile> {
    const data = await request.get<StudentProfile>('/profile')
    profile.value = data
    return data
  }

  function logout(): void {
    clearTokens()
    profile.value = null
  }

  return { profile, isLoggedIn, setSession, fetchProfile, logout }
})
