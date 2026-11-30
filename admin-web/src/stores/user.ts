import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { getAccessToken } from '@/utils/token'
import { getProfile } from '@/api/modules/auth'
import { DEV_PREVIEW_PROFILE } from '@/utils/devPreview'

/** A-A04 当前管理员信息（04 §5.1） */
export interface AdminProfile {
  id: number
  account: string
  roleId: number
  roleName: string
  roleCode: string
  /** 叶子权限码（超管返回全部 33 项） */
  permissions: string[]
}

/**
 * 管理员登录态与权限上下文（02 §3.3：菜单/按钮按权限码渲染）。
 * 权限变更后需重新登录或刷新页面生效（04 A-A04）。
 */
export const useUserStore = defineStore('adminUser', () => {
  const profile = ref<AdminProfile | null>(null)
  const isLoggedIn = computed(() => getAccessToken() !== null)
  const isSuperAdmin = computed(() => profile.value?.roleCode === 'super_admin')

  async function fetchProfile(): Promise<AdminProfile> {
    const data = await getProfile()
    profile.value = data
    return data
  }

  function hasPermission(code: string): boolean {
    if (!profile.value) return false
    if (isSuperAdmin.value) return true
    return profile.value.permissions.includes(code)
  }

  function logout(): void {
    profile.value = null
    localStorage.removeItem('yszx_admin_access')
    localStorage.removeItem('yszx_admin_refresh')
  }

  /** 布局预览身份注入（仅 dev，由路由守卫按 isDevPreview 调用；生产构建 mock 数据已剔除） */
  function applyDevPreview(): void {
    if (DEV_PREVIEW_PROFILE) profile.value = DEV_PREVIEW_PROFILE
  }

  return { profile, isLoggedIn, isSuperAdmin, fetchProfile, hasPermission, logout, applyDevPreview }
})
