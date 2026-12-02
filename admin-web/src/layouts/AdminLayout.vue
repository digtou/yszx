<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { useSettingsStore } from '@/stores/settings'
import { portalUrl } from '@/utils/portal'
import { menuGroups } from '@/router'

/**
 * 管理端布局（需求 §4.0 通用框架）：
 * 左侧固定 4 组 11 项菜单（按权限码过滤）+ 顶栏（折叠/标题/铃铛/管理员下拉）+ 内容区。
 */
const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const settingsStore = useSettingsStore()
const collapsed = ref(false)

/** Logo 加载失败回退默认标记 */
const logoFailed = ref(false)

const logoUrl = computed(() => settingsStore.settings?.logoUrl || '')
const siteName = computed(() => settingsStore.settings?.siteName || '云枢智学')

onMounted(() => {
  settingsStore.fetchSettings().catch(() => {})
})

const visibleGroups = computed(() =>
  menuGroups
    .map((group) => ({
      ...group,
      items: group.items.filter((item) => {
        if (item.superAdminOnly) return userStore.isSuperAdmin
        if (!item.permission) return true
        return userStore.hasPermission(item.permission)
      }),
    }))
    .filter((group) => group.items.length > 0),
)

const currentTitle = computed(() => String(route.meta.title ?? ''))

// 浏览器标题跟随「页面名 - 站点名」（系统设置：站点名显示在浏览器标题）
watch([currentTitle, siteName], () => {
  document.title = currentTitle.value ? `${currentTitle.value} - ${siteName.value}` : siteName.value
}, { immediate: true })

/** 一级菜单默认只展开当前激活页面所在的分组，其余折叠；手动折叠/展开仍由 el-sub-menu 自带交互 */
const defaultOpeneds = computed(() => {
  const group = visibleGroups.value.find((g) => g.items.some((item) => item.path === route.path))
  return group ? [group.title] : []
})

/** 未读通知数（通知数据未接入前恒为 0，角标隐藏） */
const noticeCount = ref(0)

/** 头像占位字符：取账号首字符（原型头像圆） */
const avatarChar = computed(() => (userStore.profile?.account || '管').charAt(0).toUpperCase())

/** 退出登录需二次确认（需求 §4.0） */
function handleLogout(): void {
  ElMessageBox.confirm('确定要退出管理后台吗？', '提示', {
    confirmButtonText: '退出登录',
    cancelButtonText: '取消',
    type: 'warning',
  })
    .then(() => {
      userStore.logout()
      router.replace('/login')
    })
    .catch(() => {})
}
</script>

<template>
  <el-container class="admin-shell">
    <el-aside :width="collapsed ? '64px' : '220px'" class="admin-aside">
      <div class="aside-logo">
        <!-- 上传 Logo 优先展示（系统设置 A-T02），失败/未设置回退默认标记 -->
        <img
          v-if="logoUrl && !logoFailed"
          :src="logoUrl"
          class="logo-img"
          alt="logo"
          @error="logoFailed = true"
        />
        <span v-else class="logo-mark">◈</span>
        <span v-show="!collapsed" class="logo-text">{{ siteName }}</span>
      </div>
      <el-menu :collapse="collapsed" :default-active="route.path" :default-openeds="defaultOpeneds" router
        background-color="#1f2430" text-color="#c6ccda" active-text-color="#667eea">
        <!-- 一级菜单：分组（点击折叠/展开二级）；二级菜单：页面项 -->
        <el-sub-menu v-for="group in visibleGroups" :key="group.title" :index="group.title">
          <template #title>
            <el-icon><component :is="group.icon" /></el-icon>
            <span class="menu-lvl1">{{ group.title }}</span>
          </template>
          <el-menu-item v-for="item in group.items" :key="item.path" :index="item.path">
            <el-icon><component :is="item.icon" /></el-icon>
            <template #title><span class="menu-lvl2">{{ item.name }}</span></template>
          </el-menu-item>
        </el-sub-menu>
      </el-menu>
    </el-aside>

    <el-container>
      <el-header class="admin-header">
        <el-icon class="collapse-btn" @click="collapsed = !collapsed">
          <Expand v-if="collapsed" />
          <Fold v-else />
        </el-icon>
        <span class="page-title">{{ currentTitle }}</span>
        <div class="header-right">
          <!-- 通知铃铛（需求 §4.0）：角标待通知数据接入后填充，为 0 时隐藏 -->
          <el-badge :value="noticeCount" :max="99" :hidden="noticeCount === 0" class="bell">
            <el-icon><Bell /></el-icon>
          </el-badge>
          <el-dropdown @command="(cmd: string) => cmd === 'logout' && handleLogout()">
            <span class="admin-entry">
              <span class="user-avatar">{{ avatarChar }}</span>
              <span>{{ userStore.profile?.account || '管理员' }}</span>
              <span class="dropdown-arrow">▾</span>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="portal">
                  <a :href="portalUrl()" target="_blank" class="plain-link">返回前台</a>
                </el-dropdown-item>
                <el-dropdown-item divided command="logout" class="logout-item">退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>

      <el-main class="admin-main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<style scoped>
.admin-shell {
  height: 100vh;
}
.admin-aside {
  background: var(--bg-sidebar);
  transition: width 0.2s;
  overflow-x: hidden;
}
.aside-logo {
  height: 60px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: #fff;
  font-weight: 700;
  font-size: 16px;
}
.logo-mark {
  color: var(--color-primary);
  font-size: 20px;
}
.logo-img {
  width: 28px;
  height: 28px;
  object-fit: contain;
  border-radius: 6px;
  flex-shrink: 0;
}
/* 一级菜单（分组）：加大加粗，与二级菜单区分 */
.menu-lvl1 {
  font-size: 15px;
  font-weight: 600;
  color: #eef2fa;
  letter-spacing: 0.5px;
}
.el-sub-menu__title:hover .menu-lvl1 {
  color: #fff;
}
/* 二级菜单（页面项）：字号更小、颜色更淡，el-sub-menu 自带层级缩进 */
.menu-lvl2 {
  font-size: 13px;
  color: #9aa4b8;
}
.el-menu-item:hover .menu-lvl2 {
  color: #fff;
}
.el-menu-item.is-active .menu-lvl2 {
  color: var(--el-menu-active-color);
}
.admin-header {
  display: flex;
  align-items: center;
  gap: 12px;
  border-bottom: 1px solid var(--border-color);
  background: #fff;
}
.collapse-btn {
  cursor: pointer;
  font-size: 18px;
}
.page-title {
  font-size: 16px;
  font-weight: 600;
  flex: 1;
}
.header-right {
  display: flex;
  align-items: center;
  gap: 16px;
}
.bell {
  cursor: pointer;
}
.admin-entry {
  cursor: pointer;
  font-size: 14px;
  color: var(--text-secondary);
  outline: none;
  display: flex;
  align-items: center;
  gap: 6px;
}
.user-avatar {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: var(--color-primary);
  color: #fff;
  font-size: 13px;
  font-weight: 600;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.dropdown-arrow {
  font-size: 12px;
}
.logout-item {
  color: #f56c6c;
}
.plain-link {
  color: inherit;
  text-decoration: none;
}
.admin-main {
  background: var(--bg-hover);
  padding: 20px;
}
</style>
