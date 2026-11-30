import type { Directive } from 'vue'
import { useUserStore } from '@/stores/user'

/**
 * v-permission 权限指令（02 §4.5）。
 *
 * 用法：v-permission="'question:edit'"；无权限时移除元素（无权限入口不展示，需求 §6）。
 * 真正鉴权由后端执行（CLAUDE.md §6.8），此处仅控制可见性。
 */
export const permissionDirective: Directive<HTMLElement, string> = {
  mounted(el, binding) {
    const code = binding.value
    if (!code) return
    const userStore = useUserStore()
    if (!userStore.hasPermission(code)) {
      el.remove()
    }
  },
}
