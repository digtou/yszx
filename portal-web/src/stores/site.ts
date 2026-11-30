import { defineStore } from 'pinia'
import { ref } from 'vue'
import { request } from '@/api/request'

/** P-S01 站点配置响应（04 §4.9，公开接口） */
export interface SiteSetting {
  siteName: string
  siteDescription: string | null
  logoUrl: string | null
  defaultAvatar: string | null
}

/** 站点名称与 Logo 兜底常量（D4-23 ⑤：siteName 空则回填「云枢智学」） */
const FALLBACK_SITE_NAME = '云枢智学'

/**
 * 站点配置（D4-23）：导航栏 Logo/名称、页脚品牌区、浏览器标题、favicon
 * 全部由后台「系统设置」驱动；平台描述不参与联动。
 */
export const useSiteStore = defineStore('site', () => {
  const setting = ref<SiteSetting>({
    siteName: FALLBACK_SITE_NAME,
    siteDescription: null,
    logoUrl: null,
    defaultAvatar: null,
  })

  async function fetch(): Promise<void> {
    try {
      const data = await request.get<SiteSetting>('/settings')
      setting.value = { ...setting.value, ...data, siteName: data.siteName || FALLBACK_SITE_NAME }
      applyDocumentTitle()
    } catch {
      // 公开接口失败不阻塞页面；兜底名称继续生效
    }
  }

  function applyDocumentTitle(): void {
    document.title = `${setting.value.siteName}`
  }

  return { setting, fetch }
})
