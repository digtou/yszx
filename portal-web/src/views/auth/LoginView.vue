<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { loginByPassword } from '@/api/modules/auth'
import { useUserStore } from '@/stores/user'

/**
 * 登录页（需求 §3.2）：账号密码 / 手机验证码 Tab。
 *
 * 骨架阶段：表单与校验已就位；后端 auth 模块落地后接口即通。
 */
const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const activeTab = ref<'password' | 'sms'>('password')
const loading = ref(false)

const passwordForm = ref({ account: '', password: '', remember: true })
const smsForm = ref({ mobile: '', code: '', countdown: 0 })

function startCountdown(): void {
  smsForm.value.countdown = 60
  const timer = setInterval(() => {
    smsForm.value.countdown -= 1
    if (smsForm.value.countdown <= 0) clearInterval(timer)
  }, 1000)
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
    ElMessage.success('登录成功')
    router.replace(String(route.query.redirect ?? '/'))
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="auth-page">
    <div class="auth-card">
      <router-link to="/" class="auth-brand">◈ 云枢智学</router-link>
      <el-tabs v-model="activeTab" stretch>
        <el-tab-pane label="账号密码登录" name="password">
          <el-form label-position="top" @submit.prevent="submitPassword">
            <el-form-item label="手机号 / 邮箱">
              <el-input v-model="passwordForm.account" placeholder="请输入手机号或邮箱" />
            </el-form-item>
            <el-form-item label="密码">
              <el-input v-model="passwordForm.password" type="password" show-password
                placeholder="请输入密码" @keyup.enter="submitPassword" />
            </el-form-item>
            <div class="form-row">
              <el-checkbox v-model="passwordForm.remember">记住我</el-checkbox>
              <router-link to="/forgot-password" class="link">忘记密码？</router-link>
            </div>
            <el-button type="primary" class="submit" :loading="loading" @click="submitPassword">
              登录
            </el-button>
          </el-form>
        </el-tab-pane>
        <el-tab-pane label="手机验证码登录" name="sms">
          <el-form label-position="top">
            <el-form-item label="手机号">
              <el-input v-model="smsForm.mobile" placeholder="请输入手机号" />
            </el-form-item>
            <el-form-item label="验证码">
              <div class="code-row">
                <el-input v-model="smsForm.code" placeholder="6 位验证码" />
                <el-button :disabled="smsForm.countdown > 0" @click="startCountdown">
                  {{ smsForm.countdown > 0 ? `${smsForm.countdown}s 后重发` : '获取验证码' }}
                </el-button>
              </div>
            </el-form-item>
            <el-button type="primary" class="submit" disabled>登录（待 auth 模块接入）</el-button>
          </el-form>
        </el-tab-pane>
      </el-tabs>
      <div class="auth-footer">
        还没有账号？<router-link to="/register" class="link">立即注册</router-link>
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
  width: 400px;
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
.form-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 8px;
}
.code-row {
  display: flex;
  gap: 8px;
  width: 100%;
}
.submit {
  width: 100%;
  margin-top: 8px;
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
