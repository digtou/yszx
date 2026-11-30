<script setup lang="ts">
import { useRoute } from 'vue-router'
import { useSiteStore } from '@/stores/site'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const site = useSiteStore()
const user = useUserStore()

const navLinks = [
  { name: 'home', label: '首页', path: '/' },
  { name: 'routes', label: '学习路线', path: '/routes' },
  { name: 'questions', label: '题库', path: '/questions' },
  { name: 'interview-config', label: 'AI面试', path: '/interview/config' },
]
</script>

<template>
  <div class="portal-shell">
    <header class="portal-nav">
      <div class="nav-inner">
        <router-link to="/" class="brand">
          <span class="brand-mark">◈</span>
          <span class="brand-name">{{ site.setting.siteName }}</span>
        </router-link>
        <nav class="nav-links">
          <router-link v-for="link in navLinks" :key="link.name" :to="link.path"
            class="nav-link" :class="{ active: route.name === link.name }">
            {{ link.label }}
          </router-link>
        </nav>
        <div class="nav-user">
          <template v-if="user.isLoggedIn">
            <el-dropdown>
              <span class="user-entry">{{ user.profile?.nickname || '学员' }} ▾</span>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item @click="$router.push('/profile')">个人中心</el-dropdown-item>
                  <el-dropdown-item @click="$router.push('/wrong-book')">我的错题</el-dropdown-item>
                  <el-dropdown-item @click="$router.push('/interview/history')">面试记录</el-dropdown-item>
                  <el-dropdown-item divided @click="user.logout(); $router.push('/login')">退出登录</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
          <template v-else>
            <el-button size="small" text @click="$router.push('/login')">登录</el-button>
            <el-button size="small" type="primary" @click="$router.push('/register')">注册</el-button>
          </template>
        </div>
      </div>
    </header>

    <main class="portal-main">
      <router-view />
    </main>

    <footer class="portal-footer">
      <div class="footer-inner">
        <p>© {{ new Date().getFullYear() }} {{ site.setting.siteName }} · AI 赋能的智能面试训练平台</p>
      </div>
    </footer>
  </div>
</template>

<style scoped>
.portal-shell {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
}
.portal-nav {
  position: sticky;
  top: 0;
  z-index: 100;
  background: var(--bg-primary);
  border-bottom: 1px solid var(--border-color);
}
.nav-inner {
  max-width: 1200px;
  margin: 0 auto;
  padding: 0 16px;
  height: 60px;
  display: flex;
  align-items: center;
  gap: 32px;
}
.brand {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 18px;
  font-weight: 700;
  color: var(--text-primary);
  text-decoration: none;
}
.brand-mark {
  color: var(--color-primary);
  font-size: 22px;
}
.nav-links {
  display: flex;
  gap: 4px;
  flex: 1;
}
.nav-link {
  padding: 6px 14px;
  border-radius: 6px;
  color: var(--text-secondary);
  text-decoration: none;
  font-size: 14px;
}
.nav-link:hover {
  color: var(--color-primary);
  background: var(--bg-hover);
}
.nav-link.active {
  color: var(--color-primary);
  font-weight: 600;
}
.nav-user {
  display: flex;
  align-items: center;
  gap: 8px;
}
.user-entry {
  cursor: pointer;
  color: var(--text-secondary);
  font-size: 14px;
  outline: none;
}
.portal-main {
  flex: 1;
}
.portal-footer {
  border-top: 1px solid var(--border-color);
  padding: 20px 0;
}
.footer-inner {
  max-width: 1200px;
  margin: 0 auto;
  padding: 0 16px;
  text-align: center;
  color: var(--text-secondary);
  font-size: 13px;
}
</style>
