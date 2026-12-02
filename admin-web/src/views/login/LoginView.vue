<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { login } from '@/api/modules/auth'
import { saveTokens } from '@/utils/token'
import { portalUrl } from '@/utils/portal'
import { useSettingsStore } from '@/stores/settings'
import { useUserStore } from '@/stores/user'

/**
 * 后台登录（需求 §4.1）：左侧品牌区 + 右侧登录表单（原型 login.html 分栏布局），
 * 管理员账号 + 密码，记住登录状态默认勾选。
 * 品牌区项目名/Logo 联动「系统设置」（A-T01 同源数据，登录前经 P-S01 公开口读取）。
 */
const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const settingsStore = useSettingsStore()

const form = ref({ account: '', password: '', remember: true })
const loading = ref(false)
const logoFailed = ref(false)

/** 项目名/Logo 跟随系统设置，未取到时回退默认（与 AdminLayout 同口径） */
const siteName = computed(() => settingsStore.settings?.siteName || '云枢智学')
const logoUrl = computed(() => settingsStore.settings?.logoUrl || '')

onMounted(() => {
  void settingsStore.fetchPublic()
})

async function submit(): Promise<void> {
  if (!form.value.account || !form.value.password) {
    ElMessage.warning('请输入账号与密码')
    return
  }
  loading.value = true
  try {
    const pair = await login({ account: form.value.account, password: form.value.password })
    saveTokens(pair.accessToken, pair.refreshToken)
    await userStore.fetchProfile()
    ElMessage.success('登录成功')
    router.replace(String(route.query.redirect ?? '/dashboard'))
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <!-- 左侧品牌区 -->
    <section class="brand-section">
      <div class="brand-content">
        <div class="brand-logo">
          <img
            v-if="logoUrl && !logoFailed"
            :src="logoUrl"
            alt="logo"
            @error="logoFailed = true"
          />
          <span v-else class="brand-mark">◈</span>
        </div>
        <h1 class="brand-title">{{ siteName }}</h1>
        <p class="brand-subtitle">AI版 · 管理后台</p>
        <ul class="brand-features">
          <li class="brand-feature">
            <span class="feature-icon"><el-icon><Collection /></el-icon></span>
            <span>题库管理 · 面试题库 · 学科管理</span>
          </li>
          <li class="brand-feature">
            <span class="feature-icon"><el-icon><User /></el-icon></span>
            <span>用户管理 · 角色权限 · 操作日志</span>
          </li>
          <li class="brand-feature">
            <span class="feature-icon"><el-icon><TrendCharts /></el-icon></span>
            <span>数据看板 · 学员管理 · 学习路线</span>
          </li>
        </ul>
      </div>
    </section>

    <!-- 右侧登录表单 -->
    <section class="form-section">
      <div class="form-container">
        <div class="form-header">
          <h2>管理员登录</h2>
          <p>请输入管理员账号和密码登录后台</p>
        </div>
        <el-form label-position="top" @submit.prevent="submit">
          <el-form-item label="管理员账号">
            <el-input v-model="form.account" class="form-input" placeholder="请输入管理员账号（用户名或手机号）">
              <template #prefix><el-icon><User /></el-icon></template>
            </el-input>
          </el-form-item>
          <el-form-item label="登录密码">
            <el-input v-model="form.password" class="form-input" type="password" show-password
              placeholder="请输入密码" @keyup.enter="submit">
              <template #prefix><el-icon><Lock /></el-icon></template>
            </el-input>
          </el-form-item>
          <div class="form-options">
            <el-checkbox v-model="form.remember">记住登录状态</el-checkbox>
            <el-tooltip content="请联系超级管理员重置密码" placement="top">
              <span class="forgot">忘记密码？</span>
            </el-tooltip>
          </div>
          <el-button class="login-btn" :loading="loading" @click="submit"><el-icon><Key /></el-icon>登 录</el-button>
          <div class="back-link">
            <a :href="portalUrl()">← 返回学员前台</a>
          </div>
        </el-form>
      </div>
    </section>
  </div>
</template>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  background: #1d1e2c;
}

/* 左侧品牌区：深色渐变 + 主题光晕（原型 login.html） */
.brand-section {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 60px;
  background: linear-gradient(135deg, #1d1e2c 0%, #2d2e4c 100%);
  position: relative;
  overflow: hidden;
}
.brand-section::before {
  content: '';
  position: absolute;
  top: -50%;
  left: -50%;
  width: 200%;
  height: 200%;
  background: radial-gradient(circle, rgba(102, 126, 234, 0.08) 0%, transparent 60%);
  animation: brand-pulse 10s ease-in-out infinite;
}
@keyframes brand-pulse {
  0%, 100% { transform: scale(1); }
  50% { transform: scale(1.15); }
}
.brand-content {
  position: relative;
  z-index: 1;
  text-align: center;
  color: #fff;
}
.brand-logo {
  width: 100px;
  height: 100px;
  margin: 0 auto 24px;
  background: linear-gradient(135deg, #667eea, #764ba2);
  border-radius: 24px;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 12px 32px rgba(102, 126, 234, 0.35);
}
.brand-mark {
  font-size: 48px;
  line-height: 1;
  color: #fff;
}
.brand-logo img {
  width: 68px;
  height: 68px;
  object-fit: contain;
}
.brand-title {
  margin: 0 0 8px;
  font-size: 28px;
  font-weight: 700;
  letter-spacing: 2px;
}
.brand-subtitle {
  margin: 0 0 40px;
  font-size: 14px;
  opacity: 0.7;
}
.brand-features {
  list-style: none;
  margin: 0 auto;
  padding: 0;
  max-width: 300px;
  display: flex;
  flex-direction: column;
  gap: 16px;
  text-align: left;
}
.brand-feature {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 14px;
  opacity: 0.85;
}
.feature-icon {
  width: 32px;
  height: 32px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(255, 255, 255, 0.1);
  border-radius: 8px;
  font-size: 16px;
}

/* 右侧登录表单 */
.form-section {
  width: 460px;
  min-width: 460px;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px;
  background: #fff;
}
.form-container {
  width: 100%;
  max-width: 360px;
}
.form-header {
  margin-bottom: 32px;
}
.form-header h2 {
  margin: 0 0 8px;
  font-size: 24px;
  font-weight: 700;
  color: var(--text-primary);
}
.form-header p {
  margin: 0;
  font-size: 14px;
  color: #909399;
}

/* 输入框：灰底圆角，聚焦白底 + 主题描边（原型样式） */
.form-input :deep(.el-input__wrapper) {
  height: 44px;
  padding: 0 14px;
  background: #f5f7fa;
  border-radius: 10px;
  box-shadow: 0 0 0 1px #e4e9f2 inset;
}
.form-input :deep(.el-input__wrapper.is-focus) {
  background: #fff;
  box-shadow: 0 0 0 1px var(--color-primary) inset, 0 0 0 3px rgba(102, 126, 234, 0.12);
}
.form-input :deep(.el-input__prefix) {
  color: #c0c4cc;
}
.login-page :deep(.el-form-item__label) {
  font-size: 14px;
  font-weight: 500;
  color: var(--text-primary);
}

.form-options {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 4px 0 24px;
}
.forgot {
  font-size: 13px;
  color: var(--color-primary);
  cursor: pointer;
}
.forgot:hover {
  text-decoration: underline;
}

/* 登录按钮：主题渐变 + 悬浮上移 */
.login-btn {
  width: 100%;
  height: 44px;
  border: none;
  border-radius: 10px;
  background: linear-gradient(135deg, #667eea, #764ba2);
  color: #fff;
  font-size: 16px;
  font-weight: 600;
  letter-spacing: 4px;
  transition: transform 0.25s, box-shadow 0.25s;
}
.login-btn:hover {
  transform: translateY(-2px);
  box-shadow: 0 6px 20px rgba(102, 126, 234, 0.4);
  background: linear-gradient(135deg, #667eea, #764ba2);
  color: #fff;
}
.login-btn:active {
  transform: translateY(0);
}

.back-link {
  text-align: center;
  margin-top: 20px;
}
.back-link a {
  font-size: 13px;
  color: #909399;
  text-decoration: none;
}
.back-link a:hover {
  color: var(--color-primary);
}

/* 窄屏：隐藏品牌区，表单占满 */
@media (max-width: 900px) {
  .brand-section {
    display: none;
  }
  .form-section {
    width: auto;
    min-width: 0;
    flex: 1;
  }
}
</style>
