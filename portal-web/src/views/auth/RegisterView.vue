<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { register, sendSmsCode } from '@/api/modules/auth'
import { useSiteStore } from '@/stores/site'
import { useUserStore } from '@/stores/user'

/**
 * 注册页（需求 §3.2；原型 prototype/portal/register.html）：
 * 左侧品牌 + 三步引导，右侧表单（手机号/验证码/密码强度/协议）。
 * 注册成功自动登录并跳首页（04 §7.16 Y8）。
 */
const router = useRouter()
const site = useSiteStore()
const userStore = useUserStore()

const form = ref({ mobile: '', code: '', password: '', confirmPassword: '', agree: false })
const countdown = ref(0)
const submitting = ref(false)
const logoFailed = ref(false)
const strength = ref<{ score: number; label: string }>({ score: 0, label: '' })

/** 左侧三步引导（原型 register-steps） */
const steps = [
  { title: '创建账号', desc: '填写手机号，设置密码' },
  { title: '完善信息', desc: '选择技术方向，定制学习计划' },
  { title: '开始训练', desc: '刷题练习，AI模拟面试' },
]

function checkStrength(pwd: string): void {
  let score = 0
  if (pwd.length >= 6) score += 1
  if (/[a-z]/.test(pwd) && /[A-Z]/.test(pwd)) score += 1
  if (/\d/.test(pwd) && /[^a-zA-Z0-9]/.test(pwd)) score += 1
  strength.value = { score, label: ['弱', '中', '强'][Math.min(score, 3) - 1] || '' }
}

async function sendCode(): Promise<void> {
  if (!/^1[3-9]\d{9}$/.test(form.value.mobile)) {
    ElMessage.warning('请输入正确的手机号')
    return
  }
  try {
    const res = await sendSmsCode({ mobile: form.value.mobile, type: 'register' })
    countdown.value = 60
    const timer = setInterval(() => {
      countdown.value -= 1
      if (countdown.value <= 0) clearInterval(timer)
    }, 1000)
    // dev 模式回显验证码（04 §7.17：生产 devCode 恒为 null 不回显）
    ElMessage.success(res.devCode ? `验证码已发送（开发验证码：${res.devCode}）` : '验证码已发送')
  } catch {
    // 错误提示已由请求拦截器统一给出
  }
}

async function submitRegister(): Promise<void> {
  const { mobile, code, password, confirmPassword, agree } = form.value
  if (!/^1[3-9]\d{9}$/.test(mobile)) {
    ElMessage.warning('请输入正确的手机号')
    return
  }
  if (!code) {
    ElMessage.warning('请输入验证码')
    return
  }
  if (password.length < 6 || password.length > 20) {
    ElMessage.warning('密码长度须为 6~20 位')
    return
  }
  if (password !== confirmPassword) {
    ElMessage.warning('两次输入的密码不一致')
    return
  }
  if (!agree) {
    ElMessage.warning('请先同意用户协议')
    return
  }

  submitting.value = true
  try {
    const pair = await register({ mobile, code, password })
    // 注册成功自动登录并跳首页（Y8）
    userStore.setSession(pair.accessToken, pair.refreshToken, true)
    void userStore.fetchProfile().catch(() => {})
    ElMessage.success('注册成功，已自动登录')
    router.replace('/')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="register-container">
    <!-- 左侧品牌 + 三步引导（<900px 隐藏） -->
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
      <p class="brand-subtitle">加入我们，开启面试训练之旅</p>

      <div class="register-steps">
        <div v-for="(s, i) in steps" :key="s.title" class="step-item" :class="{ active: i === 0 }">
          <div class="step-number">{{ i + 1 }}</div>
          <div class="step-text">
            <h4>{{ s.title }}</h4>
            <p>{{ s.desc }}</p>
          </div>
        </div>
      </div>
    </section>

    <!-- 右侧注册表单 -->
    <section class="register-section">
      <div class="register-box">
        <div class="register-header">
          <h2 class="register-title">创建新账号</h2>
          <p class="register-subtitle">注册即可获得AI面试训练资格</p>
        </div>

        <form class="register-form" @submit.prevent="submitRegister">
          <div class="form-group">
            <label>手机号</label>
            <el-input v-model="form.mobile" maxlength="11" placeholder="请输入手机号" size="large">
              <template #prefix><span class="input-emoji">📱</span></template>
            </el-input>
          </div>

          <div class="form-group">
            <label>验证码</label>
            <div class="phone-input">
              <el-input v-model="form.code" maxlength="6" placeholder="请输入验证码" size="large">
                <template #prefix><span class="input-emoji">🔐</span></template>
              </el-input>
              <el-button class="sms-btn" :disabled="countdown > 0" @click="sendCode">
                {{ countdown > 0 ? `${countdown}s后重试` : '获取验证码' }}
              </el-button>
            </div>
          </div>

          <div class="form-group">
            <label>设置密码</label>
            <el-input
              v-model="form.password"
              type="password"
              show-password
              placeholder="请设置密码（6-20位）"
              size="large"
              @input="checkStrength(form.password)"
            >
              <template #prefix><span class="input-emoji">🔒</span></template>
            </el-input>
            <div v-if="form.password" class="password-strength">
              <span class="strength-bar" :class="`s${strength.score}`" />
              <span class="strength-bar" :class="strength.score >= 2 ? `s${strength.score}` : ''" />
              <span class="strength-bar" :class="strength.score >= 3 ? `s${strength.score}` : ''" />
              <span class="strength-label">{{ strength.label }}</span>
            </div>
          </div>

          <div class="form-group">
            <label>确认密码</label>
            <el-input
              v-model="form.confirmPassword"
              type="password"
              show-password
              placeholder="请再次输入密码"
              size="large"
            >
              <template #prefix><span class="input-emoji">🔒</span></template>
            </el-input>
          </div>

          <label class="agreement">
            <el-checkbox v-model="form.agree">我已阅读并同意</el-checkbox>
            <span class="agreement-links">《用户协议》和《隐私政策》</span>
          </label>

          <el-button
            native-type="submit"
            type="primary"
            class="register-btn"
            :loading="submitting"
            @click="submitRegister"
          >
            立即注册
          </el-button>
        </form>

        <p class="login-link">
          已有账号？<router-link to="/login">立即登录</router-link>
        </p>
      </div>
    </section>
  </div>
</template>

<style scoped>
.register-container {
  display: flex;
  width: 100%;
  min-height: 100vh;
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
}

/* ---------- 左侧品牌与步骤 ---------- */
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
.register-steps {
  display: flex;
  flex-direction: column;
  gap: 24px;
}
.step-item {
  display: flex;
  align-items: center;
  gap: 16px;
}
.step-number {
  width: 40px;
  height: 40px;
  border-radius: 50%;
  background: rgb(255 255 255 / 20%);
  border: 2px solid rgb(255 255 255 / 40%);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 16px;
  font-weight: 700;
  flex-shrink: 0;
}
.step-item.active .step-number {
  background: #fff;
  color: var(--color-primary);
  border-color: #fff;
}
.step-text h4 {
  margin: 0 0 2px;
  font-size: 16px;
  font-weight: 600;
}
.step-text p {
  margin: 0;
  font-size: 13px;
  opacity: 0.8;
}

/* ---------- 右侧表单 ---------- */
.register-section {
  width: 480px;
  background: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px;
}
.register-box {
  width: 100%;
  max-width: 360px;
}
.register-header {
  margin-bottom: 32px;
}
.register-title {
  font-size: 28px;
  font-weight: 700;
  color: var(--text-primary);
  margin: 0 0 8px;
}
.register-subtitle {
  color: var(--text-secondary);
  margin: 0;
}
.form-group {
  margin-bottom: 18px;
}
.form-group label {
  display: block;
  margin-bottom: 8px;
  font-size: 14px;
  color: var(--text-primary);
  font-weight: 500;
}
.input-emoji {
  margin-right: 6px;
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
.password-strength {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 8px;
}
.strength-bar {
  width: 40px;
  height: 4px;
  border-radius: 2px;
  background: var(--border-color);
}
.strength-bar.s1 {
  background: var(--danger);
}
.strength-bar.s2 {
  background: var(--warning);
}
.strength-bar.s3 {
  background: var(--success);
}
.strength-label {
  font-size: 12px;
  color: var(--text-secondary);
}
.agreement {
  display: flex;
  align-items: center;
  gap: 4px;
  margin: 4px 0 16px;
  font-size: 13px;
  color: var(--text-secondary);
}
.agreement-links {
  color: var(--text-secondary);
}
.register-btn {
  width: 100%;
  font-size: 16px;
}
.login-link {
  text-align: center;
  margin-top: 20px;
  color: var(--text-secondary);
  font-size: 14px;
}
.login-link a {
  color: var(--color-primary);
  font-weight: 500;
  text-decoration: none;
}
.login-link a:hover {
  text-decoration: underline;
}

/* ---------- 响应式 ---------- */
@media (max-width: 900px) {
  .brand-section {
    display: none;
  }
  .register-section {
    width: 100%;
  }
}
</style>
