<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { sendSmsCode } from '@/api/modules/auth'

/**
 * 注册页（需求 §3.2）：单页表单 + 左侧步骤条引导 + 密码强度检测。
 * 骨架阶段先落地表单与验证码倒计时，注册提交待 auth 模块接入。
 */
const form = ref({ mobile: '', code: '', password: '', confirmPassword: '', agree: false })
const countdown = ref(0)

const strength = ref<{ score: number; label: string }>({ score: 0, label: '' })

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
  await sendSmsCode({ mobile: form.value.mobile, type: 'register' })
  countdown.value = 60
  const timer = setInterval(() => {
    countdown.value -= 1
    if (countdown.value <= 0) clearInterval(timer)
  }, 1000)
  ElMessage.success('验证码已发送')
}
</script>

<template>
  <div class="auth-page">
    <div class="auth-card">
      <router-link to="/" class="auth-brand">◈ 云枢智学</router-link>
      <el-form label-position="top">
        <el-form-item label="手机号">
          <el-input v-model="form.mobile" maxlength="11" placeholder="11 位手机号" />
        </el-form-item>
        <el-form-item label="验证码">
          <div class="code-row">
            <el-input v-model="form.code" maxlength="6" placeholder="6 位验证码" />
            <el-button :disabled="countdown > 0" @click="sendCode">
              {{ countdown > 0 ? `${countdown}s 后重发` : '获取验证码' }}
            </el-button>
          </div>
        </el-form-item>
        <el-form-item label="设置密码">
          <el-input v-model="form.password" type="password" show-password
            placeholder="6-20 位，含大小写字母、数字与特殊字符" @input="checkStrength(form.password)" />
          <div v-if="form.password" class="strength">
            <span class="strength-bar"><i :class="`s${strength.score}`" /></span>
            <span class="strength-label">{{ strength.label }}</span>
          </div>
        </el-form-item>
        <el-form-item label="确认密码">
          <el-input v-model="form.confirmPassword" type="password" show-password placeholder="再次输入密码" />
        </el-form-item>
        <el-checkbox v-model="form.agree">我已阅读并同意《用户协议》和《隐私政策》</el-checkbox>
        <el-button type="primary" class="submit" disabled>注册（待 auth 模块接入）</el-button>
      </el-form>
      <div class="auth-footer">
        已有账号？<router-link to="/login" class="link">立即登录</router-link>
      </div>
    </div>
  </div>
</template>

<style scoped>
.auth-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
  padding: 16px;
}
.auth-card {
  width: 420px;
  max-width: 100%;
  background: #fff;
  border-radius: 12px;
  padding: 32px;
}
.auth-brand {
  display: block;
  text-align: center;
  font-size: 20px;
  font-weight: 700;
  color: var(--color-primary);
  text-decoration: none;
  margin-bottom: 16px;
}
.code-row {
  display: flex;
  gap: 8px;
  width: 100%;
}
.strength {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 6px;
}
.strength-bar {
  flex: 1;
  height: 4px;
  border-radius: 2px;
  background: var(--border-color);
  overflow: hidden;
}
.strength-bar i {
  display: block;
  height: 100%;
  width: 33%;
}
.strength-bar .s1 {
  background: var(--danger);
}
.strength-bar .s2 {
  background: var(--warning);
  width: 66%;
}
.strength-bar .s3 {
  background: var(--success);
  width: 100%;
}
.strength-label {
  font-size: 12px;
  color: var(--text-secondary);
}
.submit {
  width: 100%;
  margin-top: 12px;
}
.auth-footer {
  text-align: center;
  font-size: 13px;
  color: var(--text-secondary);
  margin-top: 12px;
}
.link {
  color: var(--color-primary);
  text-decoration: none;
  font-size: 13px;
}
</style>
