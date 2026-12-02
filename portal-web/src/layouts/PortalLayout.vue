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
</script>

<template>
  <div class="portal-shell">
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
.brand-logo {
  width: 28px;
  height: 28px;
  object-fit: contain;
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
  display: flex;
  align-items: center;
  gap: 6px;
}
.user-avatar {
  width: 26px;
  height: 26px;
  border-radius: 50%;
  background: linear-gradient(135deg, #667eea, #764ba2);
  color: #fff;
  font-size: 12px;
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

/* ---------- 页脚 ---------- */
.portal-footer {
  background: var(--bg-primary);
  border-top: 1px solid var(--border-color);
  padding: 48px 0 24px;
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
  padding-bottom: 32px;
  border-bottom: 1px solid var(--border-color);
}
.footer-brand h3 {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 18px;
  margin: 0 0 12px;
  color: var(--text-primary);
}
.footer-logo {
  width: 24px;
  height: 24px;
  object-fit: contain;
}
.footer-brand p {
  font-size: 13px;
  color: var(--text-secondary);
  line-height: 1.8;
  margin: 0;
}
.footer-links h4 {
  font-size: 14px;
  font-weight: 600;
  margin: 0 0 14px;
  color: var(--text-primary);
}
.footer-links ul {
  list-style: none;
  margin: 0;
  padding: 0;
}
.footer-links li {
  margin-bottom: 10px;
}
.footer-links a {
  font-size: 13px;
  color: var(--text-secondary);
  text-decoration: none;
}
.footer-links a:hover {
  color: var(--color-primary);
}
.footer-bottom {
  padding-top: 20px;
  text-align: center;
}
.footer-bottom p {
  margin: 0;
  font-size: 13px;
  color: var(--text-secondary);
}
.footer-bottom .admin-entry {
  margin-top: 6px;
  font-size: 12px;
}
.footer-bottom .admin-entry a {
  color: var(--text-secondary);
  text-decoration: none;
  opacity: 0.5;
  transition: opacity 0.2s;
}
.footer-bottom .admin-entry a:hover {
  opacity: 1;
}

@media (max-width: 768px) {
  .nav-inner {
    gap: 12px;
  }
  .nav-links {
    gap: 0;
  }
  .nav-link {
    padding: 6px 8px;
    font-size: 13px;
  }
  .footer-content {
    grid-template-columns: 1fr 1fr;
  }
}
</style>
