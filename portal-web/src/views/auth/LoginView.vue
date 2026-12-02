<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { loginByPassword, loginBySms, sendSmsCode } from '@/api/modules/auth'
import { useSiteStore } from '@/stores/site'
import { useUserStore } from '@/stores/user'

/**
 * 登录页（需求 §3.2；原型 prototype/portal/login.html）：
 * 左侧品牌区（Logo/标语/四大能力）+ 右侧登录盒（账号密码 / 手机验证码 Tab、
 * 第三方入口保留置灰、注册引导）。第三方登录与验证码登录待认证模块接入后开放。
 */
const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const site = useSiteStore()

const activeTab = ref<'password' | 'sms'>('password')
const loading = ref(false)
const logoFailed = ref(false)

const passwordForm = ref({ account: '', password: '', remember: true })
const smsForm = ref({ mobile: '', code: '', countdown: 0 })

/** 品牌区四大能力（原型 feature-item） */
const brandFeatures = [
  { icon: '📚', text: '海量题库' },
  { icon: '🤖', text: 'AI面试官' },
  { icon: '📊', text: '智能分析' },
  { icon: '🎯', text: '精准推荐' },
]

/** 发送登录验证码（P-A01 type=login，不校验注册态）；dev 回显验证码 */
async function sendSms(): Promise<void> {
  if (!/^1[3-9]\d{9}$/.test(smsForm.value.mobile)) {
    ElMessage.warning('请输入正确的手机号')
    return
  }
  try {
    const res = await sendSmsCode({ mobile: smsForm.value.mobile, type: 'login' })
    smsForm.value.countdown = 60
    const timer = setInterval(() => {
      smsForm.value.countdown -= 1
      if (smsForm.value.countdown <= 0) clearInterval(timer)
    }, 1000)
    ElMessage.success(res.devCode ? `验证码已发送（开发验证码：${res.devCode}）` : '验证码已发送')
  } catch {
    // 错误提示已由请求拦截器统一给出
  }
}

async function submitPassword(): Promise<void> {
  if (!passwordForm.value.account || !passwordForm.value.password) {
    ElMessage.warning('请输入账号与密码')
    return
  }
  loading.value = true
  try {
    const pair = await loginByPassword({
      account: passwordForm.value.account,
      password: passwordForm.value.password,
    })
    userStore.setSession(pair.accessToken, pair.refreshToken, passwordForm.value.remember)
    void userStore.fetchProfile().catch(() => {
      // 个人信息拉取失败不阻塞登录（导航昵称回退「学员」）
    })
    ElMessage.success('登录成功')
    router.replace(String(route.query.redirect ?? '/'))
  } finally {
    loading.value = false
  }
}

/** 验证码登录（P-A04） */
async function submitSms(): Promise<void> {
  if (!/^1[3-9]\d{9}$/.test(smsForm.value.mobile)) {
    ElMessage.warning('请输入正确的手机号')
    return
  }
  if (!smsForm.value.code) {
    ElMessage.warning('请输入验证码')
    return
  }
  loading.value = true
  try {
    const pair = await loginBySms({
      mobile: smsForm.value.mobile,
      code: smsForm.value.code,
    })
    userStore.setSession(pair.accessToken, pair.refreshToken, passwordForm.value.remember)
    void userStore.fetchProfile().catch(() => {})
    ElMessage.success('登录成功')
    router.replace(String(route.query.redirect ?? '/'))
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-container">
    <!-- 左侧品牌区（原型 brand-section，<900px 隐藏） -->
    <section class="brand-section">
      <div class="brand-logo">
        <img
          v-if="site.setting.logoUrl && !logoFailed"
          :src="site.setting.logoUrl"
          alt="logo"
          @error="logoFailed = true"
        />
        <span v-else class="brand-mark">◈</span>
      </div>
      <h1 class="brand-title">{{ site.setting.siteName }}</h1>
      <p class="brand-subtitle">AI赋能的智能面试训练平台</p>

      <div class="brand-features">
        <div v-for="f in brandFeatures" :key="f.text" class="feature-item">
          <div class="feature-icon">{{ f.icon }}</div>
          <p class="feature-text">{{ f.text }}</p>
        </div>
      </div>
    </section>

    <!-- 右侧登录盒 -->
    <section class="login-section">
      <div class="login-box">
        <div class="login-header">
          <h2 class="login-title">欢迎回来</h2>
          <p class="login-subtitle">登录你的账户继续学习</p>
        </div>

        <!-- Tab 切换（原型自定义下划线样式） -->
        <div class="login-tabs">
          <div
            class="login-tab"
            :class="{ active: activeTab === 'password' }"
            @click="activeTab = 'password'"
          >
            账号密码登录
          </div>
          <div
            class="login-tab"
            :class="{ active: activeTab === 'sms' }"
            @click="activeTab = 'sms'"
          >
            手机验证码登录
          </div>
        </div>

        <!-- 账号密码登录 -->
        <form v-show="activeTab === 'password'" class="login-form" @submit.prevent="submitPassword">
          <div class="form-group">
            <label>手机号/邮箱</label>
            <el-input v-model="passwordForm.account" placeholder="请输入手机号或邮箱" size="large">
              <template #prefix><span class="input-emoji">👤</span></template>
            </el-input>
          </div>

          <div class="form-group">
            <label>密码</label>
            <el-input
              v-model="passwordForm.password"
              type="password"
              show-password
              placeholder="请输入密码"
              size="large"
              @keyup.enter="submitPassword"
            >
              <template #prefix><span class="input-emoji">🔒</span></template>
            </el-input>
          </div>

          <div class="form-options">
            <el-checkbox v-model="passwordForm.remember">记住我</el-checkbox>
            <router-link to="/forgot-password" class="forgot-password">忘记密码？</router-link>
          </div>

          <el-button
            native-type="submit"
            type="primary"
            class="login-btn"
            :loading="loading"
            @click="submitPassword"
          >
            登 录
          </el-button>
        </form>

        <!-- 手机验证码登录（认证模块接入后开放） -->
        <form v-show="activeTab === 'sms'" class="login-form" @submit.prevent>
          <div class="form-group">
            <label>手机号</label>
            <el-input v-model="smsForm.mobile" placeholder="请输入手机号" size="large">
              <template #prefix><span class="input-emoji">📱</span></template>
            </el-input>
          </div>

          <div class="form-group">
            <label>验证码</label>
            <div class="phone-input">
              <el-input v-model="smsForm.code" placeholder="请输入验证码" size="large">
                <template #prefix><span class="input-emoji">🔐</span></template>
              </el-input>
              <el-button
                class="sms-btn"
                :disabled="smsForm.countdown > 0"
                @click="sendSms"
              >
                {{ smsForm.countdown > 0 ? `${smsForm.countdown}s后重试` : '获取验证码' }}
              </el-button>
            </div>
          </div>

          <el-button
            type="primary"
            class="login-btn"
            :loading="loading"
            @click="submitSms"
          >
            登 录
          </el-button>
        </form>

        <!-- 第三方登录：入口保留、置灰（Y8） -->
        <div class="divider"><span>其他登录方式</span></div>
        <div class="social-login">
          <button
            v-for="s in [
              { icon: '💬', name: '微信登录' },
              { icon: '🐧', name: 'QQ登录' },
              { icon: '🐱', name: 'GitHub登录' },
            ]"
            :key="s.name"
            class="social-btn"
            :title="`${s.name}（暂未开放）`"
            type="button"
            @click="ElMessage.info('暂未开放')"
          >
            {{ s.icon }}
          </button>
        </div>

        <p class="register-link">
          还没有账号？<router-link to="/register">立即注册</router-link>
        </p>
      </div>
    </section>
  </div>
</template>

<style scoped>
.login-container {
  display: flex;
  width: 100%;
  min-height: 100vh;
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
}

/* ---------- 左侧品牌区 ---------- */
.brand-section {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 40px;
  color: #fff;
}
.brand-logo {
  width: 120px;
  height: 120px;
  background: #fff;
  border-radius: 24px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 48px;
  margin-bottom: 24px;
  box-shadow: 0 8px 32px rgb(0 0 0 / 20%);
  overflow: hidden;
}
.brand-logo img {
  width: 72px;
  height: 72px;
  object-fit: contain;
}
.brand-mark {
  color: var(--color-primary);
  font-size: 52px;
}
.brand-title {
  font-size: 36px;
  font-weight: 700;
  margin: 0 0 12px;
}
.brand-subtitle {
  font-size: 18px;
  opacity: 0.9;
  margin: 0 0 40px;
}
.brand-features {
  display: flex;
  gap: 32px;
}
.feature-item {
  text-align: center;
}
.feature-icon {
  width: 60px;
  height: 60px;
  background: rgb(255 255 255 / 20%);
  border-radius: 16px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 28px;
  margin: 0 auto 12px;
}
.feature-text {
  font-size: 14px;
  opacity: 0.9;
  margin: 0;
}

/* ---------- 右侧登录盒 ---------- */
.login-section {
  width: 480px;
  background: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px;
}
.login-box {
  width: 100%;
  max-width: 360px;
}
.login-header {
  margin-bottom: 40px;
}
.login-title {
  font-size: 28px;
  font-weight: 700;
  color: var(--text-primary);
  margin: 0 0 8px;
}
.login-subtitle {
  color: var(--text-secondary);
  margin: 0;
}

/* Tab 切换 */
.login-tabs {
  display: flex;
  margin-bottom: 32px;
  border-bottom: 2px solid var(--border-color);
}
.login-tab {
  flex: 1;
  padding: 12px 0;
  text-align: center;
  font-size: 16px;
  color: var(--text-secondary);
  cursor: pointer;
  position: relative;
  transition: color 0.2s;
}
.login-tab:hover {
  color: var(--color-primary);
}
.login-tab.active {
  color: var(--color-primary);
  font-weight: 600;
}
.login-tab.active::after {
  content: '';
  position: absolute;
  bottom: -2px;
  left: 0;
  right: 0;
  height: 2px;
  background: var(--color-primary);
}

/* 表单 */
.login-form .form-group {
  margin-bottom: 20px;
}
.login-form label {
  display: block;
  margin-bottom: 8px;
  font-size: 14px;
  color: var(--text-primary);
  font-weight: 500;
}
.input-emoji {
  margin-right: 6px;
}
.form-options {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 24px;
  font-size: 14px;
}
.forgot-password {
  color: var(--color-primary);
  cursor: pointer;
  text-decoration: none;
  font-size: 14px;
}
.forgot-password:hover {
  text-decoration: underline;
}
.login-btn {
  width: 100%;
  font-size: 16px;
}
.phone-input {
  display: flex;
  gap: 10px;
  width: 100%;
}
.phone-input :deep(.el-input) {
  flex: 1;
}
.sms-btn {
  white-space: nowrap;
}

/* 其他登录方式 */
.divider {
  display: flex;
  align-items: center;
  margin: 24px 0;
  color: var(--text-secondary);
  font-size: 13px;
}
.divider::before,
.divider::after {
  content: '';
  flex: 1;
  height: 1px;
  background: var(--border-color);
}
.divider span {
  padding: 0 16px;
}
.social-login {
  display: flex;
  justify-content: center;
  gap: 20px;
}
.social-btn {
  width: 48px;
  height: 48px;
  border: 1px solid var(--border-color);
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 24px;
  cursor: not-allowed;
  background: #fff;
  opacity: 0.55;
  padding: 0;
  transition: all 0.2s;
}
.social-btn:hover {
  border-color: var(--color-primary);
  opacity: 0.8;
}
.register-link {
  text-align: center;
  margin-top: 24px;
  color: var(--text-secondary);
  font-size: 14px;
}
.register-link a {
  color: var(--color-primary);
  font-weight: 500;
  text-decoration: none;
}
.register-link a:hover {
  text-decoration: underline;
}

/* ---------- 响应式 ---------- */
@media (max-width: 900px) {
  .brand-section {
    display: none;
  }
  .login-section {
    width: 100%;
  }
}
</style>
