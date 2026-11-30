<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules, type UploadRequestOptions } from 'element-plus'
import {
  getSettings,
  resetSettings,
  saveSettings,
  uploadImage,
  type SettingResponse,
} from '@/api/modules/settings'
import { useSettingsStore } from '@/stores/settings'

/**
 * 系统设置（04 §5.12 A-T01~A-T03 + A-F01 图片上传）：
 * 平台名称/描述 + Logo/默认头像上传（JPG/PNG、≤5MB、≤1024×1024，后端校验）。
 * 保存/恢复默认均需二次确认。
 */
const settingsStore = useSettingsStore()
const loading = ref(false)
const saving = ref(false)
const resetting = ref(false)
const formRef = ref<FormInstance>()

const form = reactive({
  siteName: '',
  siteDescription: '',
  logoUrl: '',
  defaultAvatar: '',
})

const rules: FormRules = {
  siteName: [
    { required: true, message: '请输入平台名称', trigger: 'blur' },
    { max: 50, message: '平台名称长度不能超过 50', trigger: 'blur' },
  ],
  siteDescription: [{ max: 255, message: '平台描述长度不能超过 255', trigger: 'blur' }],
}

const uploadingLogo = ref(false)
const uploadingAvatar = ref(false)

async function loadSettings(): Promise<void> {
  loading.value = true
  try {
    const data: SettingResponse = await getSettings()
    form.siteName = data.siteName
    form.siteDescription = data.siteDescription ?? ''
    form.logoUrl = data.logoUrl ?? ''
    form.defaultAvatar = data.defaultAvatar ?? ''
  } finally {
    loading.value = false
  }
}

/** 图片上传（A-F01）：预校验类型与大小，上传由后端做魔数/尺寸终检 */
async function handleUpload(options: UploadRequestOptions, kind: 'logo' | 'avatar'): Promise<void> {
  const file = options.file as File
  const isImage = ['image/jpeg', 'image/png'].includes(file.type)
  if (!isImage) {
    ElMessage.error('仅支持 JPG/PNG 格式图片')
    return
  }
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.error('图片大小不能超过 5MB')
    return
  }
  const uploading = kind === 'logo' ? uploadingLogo : uploadingAvatar
  uploading.value = true
  try {
    const { url } = await uploadImage(file)
    if (kind === 'logo') {
      form.logoUrl = url
    } else {
      form.defaultAvatar = url
    }
    ElMessage.success('上传成功，保存设置后生效')
  } finally {
    uploading.value = false
  }
}

function handleLogoUpload(options: UploadRequestOptions): Promise<void> {
  return handleUpload(options, 'logo')
}

function handleAvatarUpload(options: UploadRequestOptions): Promise<void> {
  return handleUpload(options, 'avatar')
}

async function handleSave(): Promise<void> {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  await ElMessageBox.confirm('确定要保存当前系统设置吗？', '提示', {
    confirmButtonText: '保存',
    cancelButtonText: '取消',
    type: 'warning',
  })
  saving.value = true
  try {
    const data = await saveSettings({
      siteName: form.siteName.trim(),
      siteDescription: form.siteDescription.trim() || null,
      logoUrl: form.logoUrl || null,
      defaultAvatar: form.defaultAvatar || null,
    })
    settingsStore.apply(data)
    form.siteName = data.siteName
    form.siteDescription = data.siteDescription ?? ''
    form.logoUrl = data.logoUrl ?? ''
    form.defaultAvatar = data.defaultAvatar ?? ''
    ElMessage.success('设置已保存')
  } finally {
    saving.value = false
  }
}

async function handleReset(): Promise<void> {
  await ElMessageBox.confirm('恢复默认设置将清除当前的自定义配置，确定要继续吗？', '提示', {
    confirmButtonText: '恢复默认',
    cancelButtonText: '取消',
    type: 'warning',
  })
  resetting.value = true
  try {
    const data = await resetSettings()
    settingsStore.apply(data)
    form.siteName = data.siteName
    form.siteDescription = data.siteDescription ?? ''
    form.logoUrl = data.logoUrl ?? ''
    form.defaultAvatar = data.defaultAvatar ?? ''
    ElMessage.success('已恢复默认设置')
  } finally {
    resetting.value = false
  }
}

onMounted(loadSettings)
</script>

<template>
  <div class="page">
    <el-card shadow="never" class="header-card">
      <div class="page-title">系统设置</div>
      <div class="page-sub">配置平台的基本信息与展示内容</div>
    </el-card>

    <el-card v-loading="loading" shadow="never">
      <div class="section-title">基本信息设置</div>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="110px" class="setting-form">
        <el-form-item label="平台名称" prop="siteName">
          <el-input v-model="form.siteName" maxlength="50" class="field-wide" />
          <div class="form-tip">显示在浏览器标题和页面 Logo 旁的名称</div>
        </el-form-item>
        <el-form-item label="平台描述" prop="siteDescription">
          <el-input
            v-model="form.siteDescription"
            type="textarea"
            :rows="3"
            maxlength="255"
            show-word-limit
            class="field-wide"
          />
        </el-form-item>

        <el-form-item label="平台 Logo">
          <div class="upload-row">
            <img v-if="form.logoUrl" :src="form.logoUrl" class="preview-img" alt="Logo" />
            <div v-else class="preview-img preview-empty">Logo</div>
            <el-upload
              :show-file-list="false"
              :http-request="handleLogoUpload"
              accept="image/jpeg,image/png"
            >
              <el-button :loading="uploadingLogo"><el-icon><Upload /></el-icon>上传图片</el-button>
            </el-upload>
            <el-button v-if="form.logoUrl" @click="form.logoUrl = ''"><el-icon><Delete /></el-icon>移除</el-button>
          </div>
          <div class="form-tip">支持 JPG/PNG，不超过 5MB，建议尺寸 256x256px</div>
        </el-form-item>

        <el-form-item label="默认头像">
          <div class="upload-row">
            <img v-if="form.defaultAvatar" :src="form.defaultAvatar" class="preview-img preview-avatar" alt="默认头像" />
            <div v-else class="preview-img preview-avatar preview-empty">头像</div>
            <el-upload
              :show-file-list="false"
              :http-request="handleAvatarUpload"
              accept="image/jpeg,image/png"
            >
              <el-button :loading="uploadingAvatar"><el-icon><Upload /></el-icon>上传图片</el-button>
            </el-upload>
            <el-button v-if="form.defaultAvatar" @click="form.defaultAvatar = ''"><el-icon><Delete /></el-icon>移除</el-button>
          </div>
          <div class="form-tip">用户未设置头像时显示；支持 JPG/PNG，不超过 5MB</div>
        </el-form-item>

        <el-form-item>
          <el-button type="primary" :loading="saving" @click="handleSave"><el-icon><Check /></el-icon>保存设置</el-button>
          <el-button :loading="resetting" @click="handleReset"><el-icon><RefreshLeft /></el-icon>重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>
  </div>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.page-title {
  font-size: 18px;
  font-weight: 600;
}
.page-sub {
  font-size: 13px;
  color: var(--text-secondary);
  margin-top: 4px;
}
.section-title {
  font-size: 15px;
  font-weight: 600;
  margin-bottom: 20px;
  padding-left: 10px;
  border-left: 3px solid var(--color-primary);
}
.setting-form {
  max-width: 680px;
}
.field-wide {
  width: 100%;
}
.form-tip {
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.6;
}
.upload-row {
  display: flex;
  align-items: center;
  gap: 12px;
}
.preview-img {
  width: 72px;
  height: 72px;
  border-radius: 8px;
  object-fit: cover;
  border: 1px solid var(--border-color);
}
.preview-avatar {
  border-radius: 50%;
}
.preview-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--bg-hover);
  color: var(--text-secondary);
  font-size: 12px;
}
</style>
