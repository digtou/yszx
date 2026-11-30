import type { AdminProfile } from '@/stores/user'

/**
 * 仅开发环境的布局预览开关（用户确认的临时方案，auth 接口落地后随 .env.development 一并移除）。
 *
 * 开启：.env.development 中 VITE_DEV_PREVIEW=1；开启后跳过登录直接进入布局，
 * 以「超级管理员（预览）」身份渲染全部菜单，仅供查看页面布局。
 *
 * 生产构建安全性（双重保证）：
 * 1. isDevPreview 由 import.meta.env.DEV 编译期常量折叠，生产恒为 false；
 * 2. 预览身份 mock 数据挂在 import.meta.env.DEV 三元分支下，生产构建整段剔除。
 */
export const isDevPreview = import.meta.env.DEV && import.meta.env.VITE_DEV_PREVIEW === '1'

/** 预览身份：超管（hasPermission 对超管直接放行，可渲染全部菜单） */
export const DEV_PREVIEW_PROFILE: AdminProfile | null = import.meta.env.DEV
  ? {
      id: 0,
      account: '布局预览',
      roleId: 0,
      roleName: '超级管理员（预览）',
      roleCode: 'super_admin',
      permissions: [],
    }
  : null
