<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { updateProfile, uploadAvatar } from '@/api/modules/profile'
import { useUserStore } from '@/stores/user'

/**
 * 个人中心（04 §4.8 P-M01/P-M02/P-M05；原型 prototype/portal/profile.html）：
 * 左侧身份卡（头像/昵称/做题·面试·错题统计），右侧基本信息表单与学习数据。
 * 头像上传先由前端 canvas 居中裁剪为 200×200 再上传（P-M05），保存时随资料一并提交。
 */
const userStore = useUserStore()

const loading = ref(false)
const saving = ref(false)
const avatarUploading = ref(false)
const fileInput = ref<HTMLInputElement>()

const form = reactive({
  nickname: '',
  email: '',
  gender: 0,
  avatar: '' as string | null,
})

const GENDER_OPTIONS = [
  { value: 0, label: '保密' },
  { value: 1, label: '男' },
  { value: 2, label: '女' },
]

function syncForm(): void {
  const p = userStore.profile
  if (!p) return
  form.nickname = p.nickname
  form.email = p.email ?? ''
  form.gender = p.gender
  form.avatar = p.avatar
}

onMounted(async () => {
  loading.value = true
  try {
    if (!userStore.profile) {
      await userStore.fetchProfile()
    }
    syncForm()
  } finally {
    loading.value = false
  }
})

// ---------- 头像（P-M05：前端裁剪 200×200 后上传） ----------
function pickAvatar(): void {
  fileInput.value?.click()
}

async function onAvatarChange(e: Event): Promise<void> {
  const input = e.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  if (!/^image\/(jpeg|png)$/.test(file.type)) {
    ElMessage.warning('仅支持 JPG、PNG 图片')
    return
  }
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.warning('图片大小不能超过 5MB')
    return
  }

  const objectUrl = URL.createObjectURL(file)
  const img = new Image()
  img.onload = () => {
    URL.revokeObjectURL(objectUrl)
    // 居中裁剪正方形后缩放为 200×200（P-M05：服务端不裁剪）
    const side = Math.min(img.width, img.height)
    const sx = (img.width - side) / 2
    const sy = (img.height - side) / 2
    const canvas = document.createElement('canvas')
    canvas.width = 200
    canvas.height = 200
    const ctx = canvas.getContext('2d')
    if (!ctx) return
    ctx.drawImage(img, sx, sy, side, side, 0, 0, 200, 200)
    canvas.toBlob(
      (blob) => {
        if (!blob) return
        void doUploadAvatar(new File([blob], 'avatar.jpg', { type: 'image/jpeg' }))
      },
      'image/jpeg',
      0.85,
    )
  }
  img.onerror = () => {
    URL.revokeObjectURL(objectUrl)
    ElMessage.warning('图片读取失败')
  }
  img.src = objectUrl
}

async function doUploadAvatar(file: File): Promise<void> {
  avatarUploading.value = true
  try {
    const res = await uploadAvatar(file)
    form.avatar = res.url
    ElMessage.success('头像已上传，记得点击「保存修改」')
  } finally {
    avatarUploading.value = false
  }
}

// ---------- 保存资料（P-M02） ----------
async function saveProfile(): Promise<void> {
  if (!form.nickname.trim()) {
    ElMessage.warning('请输入用户名')
    return
  }
  if (form.nickname.trim().length > 20) {
    ElMessage.warning('用户名长度不能超过 20 个字符')
    return
  }
  if (form.email && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email)) {
    ElMessage.warning('邮箱格式不正确')
    return
  }

  saving.value = true
  try {
    // 全量提交：保留个人中心未展示的字段（如学科偏好），空邮箱即清空
    const updated = await updateProfile({
      nickname: form.nickname.trim(),
      email: form.email.trim() || null,
      gender: form.gender,
      preferredSubjectId: userStore.profile?.preferredSubjectId ?? null,
      avatar: form.avatar,
    })
    userStore.profile = updated
    syncForm()
    ElMessage.success('个人信息保存成功')
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="page">
    <!-- 页头 -->
    <div class="page-header">
      <h1 class="page-title">个人中心</h1>
      <p class="page-subtitle">管理你的个人信息和账户设置</p>
    </div>

    <div v-loading="loading" class="profile-container">
      <!-- 左侧身份卡 -->
      <aside class="user-card">
        <div class="avatar-large">
          <img v-if="userStore.profile?.avatar" :src="userStore.profile.avatar" alt="avatar" />
          <span v-else>{{ (userStore.profile?.nickname || '学').charAt(0) }}</span>
        </div>
        <h2 class="user-name">{{ userStore.profile?.nickname || '-' }}</h2>
        <span class="user-role">普通学员</span>
        <div class="user-stats">
          <div class="user-stat">
            <div class="user-stat-value">{{ userStore.profile?.stats.practiceCount ?? 0 }}</div>
            <div class="user-stat-label">做题数</div>
          </div>
          <div class="user-stat">
            <div class="user-stat-value">{{ userStore.profile?.stats.interviewCount ?? 0 }}</div>
            <div class="user-stat-label">面试数</div>
          </div>
          <div class="user-stat">
            <div class="user-stat-value">{{ userStore.profile?.stats.wrongQuestionCount ?? 0 }}</div>
            <div class="user-stat-label">错题数</div>
          </div>
        </div>
        <div class="register-time" v-if="userStore.profile">
          学习第 {{ userStore.profile.study.totalDays }} 天
        </div>
      </aside>

      <!-- 右侧内容 -->
      <div class="profile-content">
        <!-- 基本信息 -->
        <div class="content-card">
          <div class="content-header">
            <h3 class="content-title">基本信息</h3>
          </div>
          <div class="content-body">
            <div class="avatar-upload">
              <div class="avatar-preview">
                <img v-if="form.avatar" :src="form.avatar" alt="avatar" />
                <span v-else>{{ (form.nickname || '学').charAt(0) }}</span>
              </div>
              <div class="avatar-info">
                <h4>修改头像</h4>
                <p>支持 JPG、PNG 格式，自动裁剪为 200×200</p>
                <el-button size="small" :loading="avatarUploading" @click="pickAvatar">
                  {{ avatarUploading ? '上传中...' : '上传头像' }}
                </el-button>
                <input
                  ref="fileInput"
                  type="file"
                  accept=".jpg,.jpeg,.png"
                  class="hidden-input"
                  @change="onAvatarChange"
                />
              </div>
            </div>

            <div class="profile-form">
              <div class="form-row">
                <div class="form-item">
                  <label>用户名</label>
                  <el-input v-model="form.nickname" maxlength="20" placeholder="1~20 个字符" />
                </div>
                <div class="form-item">
                  <label>手机号</label>
                  <el-input :model-value="userStore.profile?.mobile || ''" disabled />
                </div>
              </div>
              <div class="form-row">
                <div class="form-item">
                  <label>邮箱</label>
                  <el-input v-model="form.email" placeholder="选填，可用于登录" />
                </div>
                <div class="form-item">
                  <label>性别</label>
                  <el-select v-model="form.gender" style="width: 100%">
                    <el-option
                      v-for="g in GENDER_OPTIONS"
                      :key="g.value"
                      :label="g.label"
                      :value="g.value"
                    />
                  </el-select>
                </div>
              </div>
              <div class="form-actions">
                <el-button type="primary" :loading="saving" @click="saveProfile">保存修改</el-button>
              </div>
            </div>
          </div>
        </div>

        <!-- 学习数据 -->
        <div class="content-card">
          <div class="content-header">
            <h3 class="content-title">学习数据</h3>
          </div>
          <div class="content-body">
            <div class="learning-grid">
              <div class="learning-item">
                <div class="learning-icon">📚</div>
                <div class="learning-value">{{ userStore.profile?.stats.practiceCount ?? 0 }}</div>
                <div class="learning-label">已完成题目</div>
              </div>
              <div class="learning-item">
                <div class="learning-icon">✅</div>
                <div class="learning-value">{{ userStore.profile?.study.accuracyRate ?? 0 }}%</div>
                <div class="learning-label">正确率</div>
              </div>
              <div class="learning-item">
                <div class="learning-icon">🤖</div>
                <div class="learning-value">{{ userStore.profile?.stats.interviewCount ?? 0 }}</div>
                <div class="learning-label">AI面试次数</div>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.page {
  max-width: 1200px;
  margin: 0 auto;
  padding: 32px 16px 48px;
}
.page-header {
  margin-bottom: 24px;
}
.page-title {
  margin: 0 0 6px;
  font-size: 26px;
  font-weight: 700;
  color: var(--text-primary);
}
.page-subtitle {
  margin: 0;
  color: var(--text-secondary);
  font-size: 14px;
}

/* ---------- 布局 ---------- */
.profile-container {
  display: grid;
  grid-template-columns: 280px 1fr;
  gap: 24px;
  align-items: start;
}

/* 左侧身份卡 */
.user-card {
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 16px;
  padding: 32px 20px;
  text-align: center;
}
.avatar-large {
  width: 88px;
  height: 88px;
  margin: 0 auto 14px;
  border-radius: 50%;
  overflow: hidden;
  background: linear-gradient(135deg, #667eea, #764ba2);
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 32px;
  font-weight: 700;
}
.avatar-large img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.user-name {
  margin: 0 0 8px;
  font-size: 20px;
  font-weight: 700;
  color: var(--text-primary);
}
.user-role {
  display: inline-block;
  padding: 2px 12px;
  border-radius: 12px;
  background: var(--bg-hover);
  color: var(--color-primary);
  font-size: 12px;
}
.user-stats {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
  margin-top: 24px;
}
.user-stat-value {
  font-size: 20px;
  font-weight: 700;
  color: var(--text-primary);
}
.user-stat-label {
  font-size: 12px;
  color: var(--text-secondary);
  margin-top: 2px;
}
.register-time {
  margin-top: 18px;
  padding-top: 14px;
  border-top: 1px dashed var(--border-color);
  font-size: 12px;
  color: var(--text-secondary);
}

/* 右侧卡片 */
.profile-content {
  display: flex;
  flex-direction: column;
  gap: 24px;
}
.content-card {
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 16px;
  overflow: hidden;
}
.content-header {
  padding: 18px 24px;
  border-bottom: 1px solid var(--border-color);
}
.content-title {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  color: var(--text-primary);
}
.content-body {
  padding: 24px;
}

/* 头像上传 */
.avatar-upload {
  display: flex;
  align-items: center;
  gap: 20px;
}
.avatar-preview {
  width: 72px;
  height: 72px;
  border-radius: 50%;
  overflow: hidden;
  background: linear-gradient(135deg, #667eea, #764ba2);
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 26px;
  font-weight: 700;
  flex-shrink: 0;
}
.avatar-preview img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.avatar-info h4 {
  margin: 0 0 4px;
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
}
.avatar-info p {
  margin: 0 0 10px;
  font-size: 12px;
  color: var(--text-secondary);
}
.hidden-input {
  display: none;
}

/* 表单 */
.profile-form {
  margin-top: 24px;
}
.form-row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
  margin-bottom: 16px;
}
.form-item label {
  display: block;
  margin-bottom: 8px;
  font-size: 13px;
  color: var(--text-secondary);
}
.form-actions {
  text-align: right;
  margin-top: 20px;
}

/* 学习数据 */
.learning-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 16px;
}
.learning-item {
  text-align: center;
  padding: 20px 12px;
  background: var(--bg-section);
  border-radius: 12px;
}
.learning-icon {
  font-size: 26px;
  margin-bottom: 8px;
}
.learning-value {
  font-size: 24px;
  font-weight: 700;
  color: var(--text-primary);
}
.learning-label {
  font-size: 12px;
  color: var(--text-secondary);
  margin-top: 4px;
}

/* 响应式 */
@media (max-width: 900px) {
  .profile-container {
    grid-template-columns: 1fr;
  }
  .form-row {
    grid-template-columns: 1fr;
  }
  .learning-grid {
    grid-template-columns: 1fr;
  }
}
</style>
