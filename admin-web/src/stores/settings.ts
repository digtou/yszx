import { defineStore } from 'pinia'
import { ref } from 'vue'
import { getSettings, type SettingResponse } from '@/api/modules/settings'

/**
 * 系统设置上下文（A-T01）：布局标题/Logo 与页面共享。
 * 设置保存/重置后调用 apply 更新，侧栏即时刷新。
 */
export const useSettingsStore = defineStore('adminSettings', () => {
  const settings = ref<SettingResponse | null>(null)

  async function fetchSettings(): Promise<void> {
    settings.value = await getSettings()
  }

  /** 设置保存/重置后回填，避免重复请求 */
  function apply(data: SettingResponse): void {
    settings.value = data
  }

  return { settings, fetchSettings, apply }
})
