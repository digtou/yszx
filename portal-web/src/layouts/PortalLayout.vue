<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { adminUrl } from '@/utils/admin'
import { useSiteStore } from '@/stores/site'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const site = useSiteStore()
const user = useUserStore()

/** Logo 加载失败回退内置标记（D4-23 ⑤） */
const logoFailed = ref(false)

/** 头像图加载失败按 URL 记录并回退首字母（换新头像后自动重试） */
const brokenAvatars = reactive(new Set<string>())

const navLinks = [
  { name: 'home', label: '首页', path: '/' },
  { name: 'routes', label: '学习路线', path: '/routes' },
  { name: 'questions', label: '题库', path: '/questions' },
  { name: 'interview-config', label: 'AI面试', path: '/interview/config' },
]

/** 报头眉条日期（纯展示，编辑部日期行） */
const todayText = new Date().toLocaleDateString('zh-CN', {
  year: 'numeric',
  month: 'long',
  day: 'numeric',
  weekday: 'long',
})
</script>

<template>
  <div class="portal-shell">
    <!-- 报头眉条：日期 + 平台标语（纯装饰） -->
    <div class="edition-bar">
      <div class="edition-inner">
        <span class="edition-date">{{ todayText }}</span>
        <span class="edition-motto">AI 赋能的智能学习平台 · 每日更新</span>
      </div>
    </div>
    <header class="portal-nav">
      <div class="nav-inner">
        <router-link to="/" class="brand">
          <img
            v-if="site.setting.logoUrl && !logoFailed"
            :src="site.setting.logoUrl"
            class="brand-logo"
            alt="logo"
            @error="logoFailed = true"
          />
          <span v-else class="brand-mark">◈</span>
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
              <span class="user-entry">
                <span class="user-avatar">
                  <img
                    v-if="user.profile?.avatar && !brokenAvatars.has(user.profile.avatar)"
                    :src="user.profile.avatar"
                    alt="avatar"
                    @error="brokenAvatars.add(user.profile!.avatar)"
                  />
                  <template v-else>{{ (user.profile?.nickname || '学').charAt(0) }}</template>
                </span>
                {{ user.profile?.nickname || '学员' }} ▾
              </span>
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

    <!-- 页脚（原型 index.html footer：品牌 + 三列链接 + 备案行） -->
    <footer class="portal-footer">
      <div class="footer-inner">
        <div class="footer-content">
          <div class="footer-brand">
            <h3>
              <img
                v-if="site.setting.logoUrl && !logoFailed"
                :src="site.setting.logoUrl"
                class="footer-logo"
                alt="logo"
                @error="logoFailed = true"
              />
              <span v-else class="brand-mark">◈</span>
              {{ site.setting.siteName }}
            </h3>
            <p>AI赋能的智能面试训练平台，助力每一位开发者拿到心仪的Offer。</p>
          </div>
          <div class="footer-links">
            <h4>产品</h4>
            <ul>
              <li><router-link to="/routes">学习路线</router-link></li>
              <li><router-link to="/questions">题库</router-link></li>
              <li><router-link to="/interview/config">AI面试</router-link></li>
            </ul>
          </div>
          <div class="footer-links">
            <h4>支持</h4>
            <ul>
              <li><a href="javascript:void(0)">帮助中心</a></li>
              <li><a href="javascript:void(0)">意见反馈</a></li>
              <li><a href="javascript:void(0)">联系我们</a></li>
            </ul>
          </div>
          <div class="footer-links">
            <h4>关于</h4>
            <ul>
              <li><a href="javascript:void(0)">关于我们</a></li>
              <li><a href="javascript:void(0)">用户协议</a></li>
              <li><a href="javascript:void(0)">隐私政策</a></li>
            </ul>
          </div>
        </div>

        <div class="footer-bottom">
          <p>© {{ new Date().getFullYear() }} {{ site.setting.siteName }} 版权所有</p>
          <p class="admin-entry">
            <a :href="adminUrl()" title="管理后台入口">⚙ 管理后台</a>
          </p>
        </div>
      </div>
    </footer>
  </div>
</template>

<style scoped>
/* ==================== 报头眉条 ==================== */
.portal-shell {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
}
.edition-bar {
  background: var(--text-primary);
  color: #e9e2d2;
  font-size: 12px;
  letter-spacing: 0.14em;
}
.edition-inner {
  max-width: 1200px;
  margin: 0 auto;
  padding: 7px 16px;
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.edition-date {
  font-family: var(--font-display);
  letter-spacing: 0.08em;
}
.edition-motto {
  opacity: 0.72;
}

/* ==================== 导航（报头） ==================== */
.portal-nav {
  position: sticky;
  top: 0;
  z-index: 100;
  background: var(--bg-primary);
  /* 双线报头：重墨细线 + 发丝线 */
  border-bottom: 1px solid var(--border-color);
  box-shadow: 0 3px 0 -1px var(--text-primary);
}
.nav-inner {
  max-width: 1200px;
  margin: 0 auto;
  padding: 0 16px;
  height: 64px;
  display: flex;
  align-items: center;
  gap: 36px;
}
.brand {
  display: flex;
  align-items: baseline;
  gap: 9px;
  font-size: 21px;
  font-weight: 700;
  font-family: var(--font-display);
  letter-spacing: 0.04em;
  color: var(--text-primary);
  text-decoration: none;
}
.brand-logo {
  width: 26px;
  height: 26px;
  object-fit: contain;
  align-self: center;
}
.brand-mark {
  color: var(--color-primary);
  font-size: 20px;
}
.nav-links {
  display: flex;
  gap: 6px;
  flex: 1;
  align-items: center;
}
.nav-link {
  padding: 8px 12px;
  color: var(--text-secondary);
  text-decoration: none;
  font-size: 14px;
  letter-spacing: 0.16em;
  border-bottom: 2px solid transparent;
  transition: color 0.18s ease, border-color 0.18s ease;
}
.nav-link:hover {
  color: var(--text-primary);
  border-bottom-color: var(--border-color);
}
.nav-link.active {
  color: var(--text-primary);
  font-weight: 600;
  border-bottom-color: var(--color-primary);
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
  display: flex;
  align-items: center;
  gap: 7px;
  letter-spacing: 0.04em;
}
.user-entry:hover {
  color: var(--text-primary);
}
.user-avatar {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: var(--text-primary);
  color: #f4efe3;
  font-family: var(--font-display);
  font-size: 13px;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  flex-shrink: 0;
}
.user-avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.portal-main {
  flex: 1;
}

/* ==================== 页脚（墨块） ==================== */
.portal-footer {
  background: var(--text-primary);
  color: #cfc7b4;
  padding: 52px 0 26px;
  margin-top: 56px;
  border-top: 3px solid var(--color-primary);
}
.footer-inner {
  max-width: 1200px;
  margin: 0 auto;
  padding: 0 16px;
}
.footer-content {
  display: grid;
  grid-template-columns: 2fr 1fr 1fr 1fr;
  gap: 32px;
  padding-bottom: 34px;
  border-bottom: 1px solid rgb(233 226 210 / 18%);
}
.footer-brand h3 {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 19px;
  margin: 0 0 14px;
  color: #f4efe3;
  font-family: var(--font-display);
  letter-spacing: 0.04em;
}
.footer-logo {
  width: 24px;
  height: 24px;
  object-fit: contain;
}
.footer-brand p {
  font-size: 13px;
  color: #a49b87;
  line-height: 1.9;
  margin: 0;
  max-width: 320px;
}
.footer-links h4 {
  font-size: 13px;
  font-weight: 600;
  margin: 0 0 16px;
  color: var(--color-primary-light);
  letter-spacing: 0.22em;
  text-transform: uppercase;
  font-family: var(--font-display);
}
.footer-links ul {
  list-style: none;
  margin: 0;
  padding: 0;
}
.footer-links li {
  margin-bottom: 11px;
}
.footer-links a {
  font-size: 13px;
  color: #a49b87;
  text-decoration: none;
  letter-spacing: 0.05em;
  transition: color 0.18s ease;
}
.footer-links a:hover {
  color: #f4efe3;
}
.footer-bottom {
  padding-top: 22px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}
.footer-bottom p {
  margin: 0;
  font-size: 12px;
  color: #8d8471;
  letter-spacing: 0.08em;
}
.footer-bottom .admin-entry a {
  color: #8d8471;
  text-decoration: none;
  opacity: 0.7;
  transition: opacity 0.2s;
  letter-spacing: 0.1em;
}
.footer-bottom .admin-entry a:hover {
  opacity: 1;
  color: #cfc7b4;
}

@media (max-width: 768px) {
  .edition-motto {
    display: none;
  }
  .nav-inner {
    gap: 12px;
  }
  .nav-links {
    gap: 0;
  }
  .nav-link {
    padding: 6px 8px;
    font-size: 13px;
    letter-spacing: 0.08em;
  }
  .footer-content {
    grid-template-columns: 1fr 1fr;
  }
  .footer-bottom {
    flex-direction: column;
    text-align: center;
  }
}
</style>
