<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  confirmImport,
  createCourse,
  deleteCourse,
  downloadImportTemplate,
  formatDuration,
  getCourseList,
  getCourseStats,
  previewImport,
  updateCourse,
  type CourseRow,
  type CourseSaveRequest,
  type CourseStats,
  type ImportPreview,
} from '@/api/modules/courses'

/**
 * B站课程库（需求 §4.3.2 / 04 §5.4 A-C01~A-C08）：
 * 统计卡 3 + 筛选（标题防抖搜索/学科/来源）+ 表格 + 新增/编辑弹窗 + 批量导入（两段式）。
 * 学科字典随 A-C01 返回（页面只依赖 course:* 权限组）；
 * 所属学科为有序多选（第一个为主学科，「其他学科」兜底=空数组）。
 */
const loading = ref(false)
const stats = ref<CourseStats | null>(null)
/** 封面加载失败的课程（外链失效时回退占位图） */
const coverFailed = reactive(new Set<number>())

/**
 * 封面展示地址：
 * ① http → https 归一（B 站 CDN 双协议支持，https 部署下 http 图会被浏览器混合内容拦截）；
 * ② 配合 img 的 referrerpolicy="no-referrer" 绕过 hdslb.com 的 Referer 防盗链（带 Referer 返回 403）。
 */
function coverSrc(url: string): string {
  return url.replace(/^http:\/\//i, 'https://')
}
const rows = ref<CourseRow[]>([])
const total = ref(0)
const filters = reactive({ keyword: '', subjectId: undefined as number | undefined, source: undefined as number | undefined })
const paging = reactive({ page: 1, pageSize: 10 })

const statCards = [
  { key: 'courseCount', label: '课程总数', icon: '🎬', color: '#667eea' },
  { key: 'totalDurationHours', label: '总时长（小时）', icon: '⏱️', color: '#43e97b' },
  { key: 'subjectCount', label: '关联学科数', icon: '📚', color: '#fa709a' },
] as const

function statValue(key: keyof CourseStats): string {
  return stats.value ? String(stats.value[key]) : '--'
}

function hexToRgba(hex: string, alpha: number): string {
  const raw = hex.replace('#', '')
  const num = parseInt(raw, 16)
  return `rgba(${num >> 16}, ${(num >> 8) & 0xff}, ${num & 0xff}, ${alpha})`
}

const subjectDict = () => stats.value?.subjects ?? []

async function loadAll(): Promise<void> {
  loading.value = true
  try {
    const [statData, pageData] = await Promise.all([
      getCourseStats(),
      getCourseList({
        keyword: filters.keyword.trim() || undefined,
        subjectId: filters.subjectId,
        source: filters.source,
        page: paging.page,
        pageSize: paging.pageSize,
      }),
    ])
    stats.value = statData
    rows.value = pageData.list
    total.value = pageData.total
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  paging.page = 1
  loadAll()
}

let searchTimer: ReturnType<typeof setTimeout> | null = null
function handleKeywordInput(): void {
  if (searchTimer) clearTimeout(searchTimer)
  searchTimer = setTimeout(handleSearch, 300)
}

function resetFilters(): void {
  filters.keyword = ''
  filters.subjectId = undefined
  filters.source = undefined
  paging.page = 1
  loadAll()
}

function handlePageChange(page: number): void {
  paging.page = page
  loadAll()
}

function handleSizeChange(size: number): void {
  paging.pageSize = size
  paging.page = 1
  loadAll()
}

// ---------- 新增 / 编辑 ----------
const dialogVisible = ref(false)
const dialogSaving = ref(false)
const editingId = ref<number | null>(null)
const formRef = ref<FormInstance>()
const form = reactive({
  name: '',
  bvid: '',
  coverUrl: '',
  durationText: '',
  source: 1,
  link: '',
  subjectIds: [] as number[],
})

/** 「其他学科」在多选中的占位值（对应 API 的空数组） */
const OTHER_SUBJECT_VALUE = 0

const rules: FormRules = {
  name: [
    { required: true, message: '请输入课程名称', trigger: 'blur' },
    { max: 100, message: '课程名称长度不能超过 100', trigger: 'blur' },
  ],
  bvid: [{ max: 20, message: 'BV号长度不能超过 20', trigger: 'blur' }],
  coverUrl: [{ max: 500, message: '封面 URL 长度不能超过 500', trigger: 'blur' }],
  link: [{ max: 500, message: '课程链接长度不能超过 500', trigger: 'blur' }],
  subjectIds: [
    {
      validator: (_rule, value: number[], callback) => {
        if (!value || value.length === 0) callback(new Error('请选择所属学科（可选「其他学科」兜底）'))
        else callback()
      },
      trigger: 'change',
    },
  ],
  durationText: [
    {
      validator: (_rule, value: string, callback) => {
        if (!value || !value.trim()) {
          callback(new Error('请输入时长'))
          return
        }
        if (!parseDuration(value.trim())) {
          callback(new Error('格式：小时:分钟，例如 15:30'))
          return
        }
        callback()
      },
      trigger: 'blur',
    },
  ],
}

/** 「小时:分钟」→ 分钟；纯数字视为分钟 */
function parseDuration(text: string): number | null {
  if (/^\d+$/.test(text)) {
    const minutes = Number(text)
    return minutes >= 1 && minutes <= 100000 ? minutes : null
  }
  const match = text.match(/^(\d{1,4}):([0-5]\d)$/)
  if (!match) return null
  const minutes = Number(match[1]) * 60 + Number(match[2])
  return minutes >= 1 && minutes <= 100000 ? minutes : null
}

/** 「其他学科」与真实学科不可混选（第一个真实学科 = 主学科） */
function handleSubjectChange(value: number[]): void {
  if (value.includes(OTHER_SUBJECT_VALUE)) {
    form.subjectIds = value.length > 1 ? [OTHER_SUBJECT_VALUE] : [OTHER_SUBJECT_VALUE]
  }
}

function openCreate(): void {
  editingId.value = null
  form.name = ''
  form.bvid = ''
  form.coverUrl = ''
  form.durationText = ''
  form.source = 1
  form.link = ''
  form.subjectIds = []
  dialogVisible.value = true
}

function openEdit(row: CourseRow): void {
  editingId.value = row.id
  form.name = row.name
  form.bvid = row.bvid ?? ''
  form.coverUrl = row.coverUrl ?? ''
  form.durationText = formatDuration(row.durationMinutes)
  form.source = row.source
  form.link = row.link ?? ''
  form.subjectIds = row.subjects.map((s) => s.id)
  dialogVisible.value = true
}

async function submitForm(): Promise<void> {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  const durationMinutes = parseDuration(form.durationText.trim())
  if (!durationMinutes) return
  const realIds = form.subjectIds.filter((id) => id !== OTHER_SUBJECT_VALUE)
  const payload: CourseSaveRequest = {
    name: form.name.trim(),
    bvid: form.bvid.trim() || null,
    coverUrl: form.coverUrl.trim() || null,
    durationMinutes,
    source: form.source,
    link: form.link.trim() || null,
    subjectIds: form.subjectIds.includes(OTHER_SUBJECT_VALUE) ? [] : realIds,
  }
  dialogSaving.value = true
  try {
    if (editingId.value === null) {
      await createCourse(payload)
      ElMessage.success('新增课程成功')
    } else {
      await updateCourse(editingId.value, payload)
      ElMessage.success('保存修改成功')
    }
    dialogVisible.value = false
    await loadAll()
  } finally {
    dialogSaving.value = false
  }
}

async function handleDelete(row: CourseRow): Promise<void> {
  await ElMessageBox.confirm(`删除后不可恢复，确定要删除课程「${row.name}」吗？`, '提示', {
    confirmButtonText: '删除',
    cancelButtonText: '取消',
    type: 'error',
  })
  await deleteCourse(row.id)
  ElMessage.success('删除成功')
  await loadAll()
}

// ---------- 批量导入（两段式） ----------
const importVisible = ref(false)
const importing = ref(false)
const uploadingFile = ref<File | null>(null)
const preview = ref<ImportPreview | null>(null)
/** 导入行级校验错误（30005 fileErrors），展示在弹窗内便于按行修正 */
const importErrors = ref<Array<{ row: number; field: string; reason: string }>>([])

function openImport(): void {
  uploadingFile.value = null
  preview.value = null
  importErrors.value = []
  importVisible.value = true
}

function handleFileChange(uploadFile: { raw?: File }): void {
  const file = uploadFile.raw
  if (!file) return
  uploadingFile.value = file
  preview.value = null
  doPreview(file)
}

async function doPreview(file: File): Promise<void> {
  importing.value = true
  importErrors.value = []
  try {
    preview.value = await previewImport(file)
  } catch (err) {
    // 30005 整份拒绝：把 fileErrors 行级明细取出来展示（全局仅弹「导入校验失败」）
    const data = (err as { response?: { data?: { fileErrors?: Array<{ row: number; field: string; reason: string }> } } })
      ?.response?.data
    importErrors.value = data?.fileErrors ?? []
    uploadingFile.value = null
    preview.value = null
  } finally {
    importing.value = false
  }
}

async function handleConfirmImport(): Promise<void> {
  if (!preview.value) return
  importing.value = true
  try {
    const result = await confirmImport(preview.value.previewToken)
    ElMessage.success(`导入完成：新增 ${result.createCount} 门、更新 ${result.updateCount} 门`)
    importVisible.value = false
    await loadAll()
  } finally {
    importing.value = false
  }
}

async function handleDownloadTemplate(): Promise<void> {
  await downloadImportTemplate()
  ElMessage.success('模板下载成功')
}

function actionTagType(action: string): 'success' | 'warning' | 'info' {
  if (action === '新增') return 'success'
  if (action === '覆盖更新') return 'warning'
  return 'info'
}

onMounted(loadAll)
</script>

<template>
  <div class="page">
    <!-- 统计卡 3（A-C01） -->
    <div class="stat-grid">
      <div v-for="item in statCards" :key="item.key" class="stat-card">
        <div class="stat-icon" :style="{ background: hexToRgba(item.color, 0.12) }">{{ item.icon }}</div>
        <div class="stat-info">
          <div class="stat-value">{{ statValue(item.key) }}</div>
          <div class="stat-label">{{ item.label }}</div>
        </div>
      </div>
    </div>

    <!-- 筛选栏 -->
    <el-card shadow="never" class="filter-card">
      <div class="filter-bar">
        <el-input
          v-model="filters.keyword"
          placeholder="搜索课程标题..."
          clearable
          class="filter-keyword"
          @input="handleKeywordInput"
          @keyup.enter="handleSearch"
          @clear="handleSearch"
        >
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-select v-model="filters.subjectId" placeholder="全部学科" clearable class="filter-select" @change="handleSearch">
          <el-option label="其他学科" :value="0" />
          <el-option v-for="subject in subjectDict()" :key="subject.id" :label="subject.name" :value="subject.id" />
        </el-select>
        <el-select v-model="filters.source" placeholder="全部来源" clearable class="filter-select" @change="handleSearch">
          <el-option label="B站" :value="1" />
          <el-option label="其他" :value="2" />
        </el-select>
        <el-button type="primary" @click="handleSearch"><el-icon><Search /></el-icon>查询</el-button>
        <el-button @click="resetFilters"><el-icon><RefreshLeft /></el-icon>重置</el-button>
        <div class="filter-actions">
          <el-button v-permission="'course:add'" type="primary" @click="openCreate">
            <el-icon><Plus /></el-icon>新增课程
          </el-button>
          <el-button v-permission="'course:add'" @click="openImport">
            <el-icon><Upload /></el-icon>批量导入
          </el-button>
        </div>
      </div>
    </el-card>

    <!-- 课程表格 -->
    <el-card shadow="never">
      <el-table v-loading="loading" :data="rows" empty-text="没有找到匹配的课程">
        <el-table-column type="index" label="序号" width="70" align="center" />
        <el-table-column label="封面" width="170">
          <template #default="{ row }">
            <img
              v-if="row.coverUrl && !coverFailed.has(row.id)"
              :src="coverSrc(row.coverUrl)"
              class="course-cover"
              alt="封面"
              referrerpolicy="no-referrer"
              @error="coverFailed.add(row.id)"
            />
            <div v-else class="course-cover cover-empty">无封面</div>
          </template>
        </el-table-column>
        <el-table-column label="课程名称" min-width="220">
          <template #default="{ row }">
            <div class="course-name">
              <a v-if="row.link" :href="row.link" target="_blank" class="course-link">{{ row.name }}</a>
              <span v-else>{{ row.name }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="BV号" width="130">
          <template #default="{ row }">
            <span class="bvid-text">{{ row.bvid || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="时长" width="110">
          <template #default="{ row }">{{ formatDuration(row.durationMinutes) }}</template>
        </el-table-column>
        <el-table-column label="学科" min-width="180">
          <template #default="{ row }">
            <el-tag v-for="subject in row.subjects" :key="subject.id" size="small" effect="plain" class="subject-tag">
              {{ subject.name }}
            </el-tag>
            <el-tag v-if="!row.subjects.length" size="small" type="info" effect="plain">其他学科</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="来源" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.source === 1 ? 'danger' : 'info'" size="small" effect="light">
              {{ row.source === 1 ? 'B站' : '其他' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button v-permission="'course:edit'" link type="primary" @click="openEdit(row)">
              <el-icon><EditPen /></el-icon>编辑
            </el-button>
            <el-button v-permission="'course:delete'" link type="danger" @click="handleDelete(row)">
              <el-icon><Delete /></el-icon>删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination
        class="pager"
        background
        layout="total, sizes, prev, pager, next, jumper"
        :total="total"
        :current-page="paging.page"
        :page-size="paging.pageSize"
        :page-sizes="[10, 20, 50, 100]"
        @current-change="handlePageChange"
        @size-change="handleSizeChange"
      />
    </el-card>

    <!-- 新增 / 编辑课程弹窗 -->
    <el-dialog
      v-model="dialogVisible"
      :title="editingId === null ? '新增课程' : '编辑课程'"
      width="560px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="课程名称" prop="name">
          <el-input v-model="form.name" placeholder="请输入课程名称" maxlength="100" />
        </el-form-item>
        <el-form-item label="BV号" prop="bvid">
          <el-input v-model="form.bvid" placeholder="选填，如 BV1xx411c7mD（全库唯一）" maxlength="20" />
        </el-form-item>
        <el-form-item label="封面图片" prop="coverUrl">
          <el-input v-model="form.coverUrl" placeholder="选填，封面图片 URL" maxlength="500" />
        </el-form-item>
        <el-form-item label="时长" prop="durationText">
          <el-input v-model="form.durationText" placeholder="格式 小时:分钟，例如 15:30" maxlength="10" />
          <div class="form-tip">格式：小时:分钟，也可直接填分钟数</div>
        </el-form-item>
        <el-form-item label="所属学科" prop="subjectIds">
          <el-select
            v-model="form.subjectIds"
            multiple
            filterable
            placeholder="请选择学科（可多选，第一个为主学科）"
            style="width: 100%"
            @change="handleSubjectChange"
          >
            <el-option v-for="subject in subjectDict()" :key="subject.id" :label="subject.name" :value="subject.id" />
            <el-option label="其他学科" :value="OTHER_SUBJECT_VALUE" />
          </el-select>
          <div class="form-tip">按选择顺序，第一个为主学科；不属于任何已有学科时选「其他学科」</div>
        </el-form-item>
        <el-form-item label="来源" prop="source">
          <el-radio-group v-model="form.source">
            <el-radio :value="1">B站</el-radio>
            <el-radio :value="2">其他</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="课程链接" prop="link">
          <el-input v-model="form.link" placeholder="选填，课程播放链接" maxlength="500" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false"><el-icon><Close /></el-icon>取消</el-button>
        <el-button type="primary" :loading="dialogSaving" @click="submitForm">
          <el-icon><Check /></el-icon>{{ editingId === null ? '确认新增' : '保存修改' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- 批量导入弹窗（两段式） -->
    <el-dialog v-model="importVisible" title="批量导入B站课程" width="720px" destroy-on-close>
      <div class="import-body">
        <div class="import-toolbar">
          <el-upload
            :show-file-list="false"
            :auto-upload="false"
            accept=".xlsx,.xls"
            :on-change="handleFileChange"
          >
            <el-button :loading="importing"><el-icon><Upload /></el-icon>选择 Excel 文件</el-button>
          </el-upload>
          <el-button @click="handleDownloadTemplate"><el-icon><Download /></el-icon>下载导入模板</el-button>
          <span class="import-hint">支持 .xlsx / .xls，≤5MB，≤2000 行；Excel 为空的可选列按空值写入</span>
        </div>

        <!-- 行级校验错误明细（30005 整份拒绝） -->
        <el-alert
          v-if="importErrors.length"
          type="error"
          :closable="false"
          class="import-summary"
          show-icon
        >
          <template #title>
            导入校验失败（共 {{ importErrors.length }} 处错误），请修正后重新上传：
          </template>
        </el-alert>
        <div v-if="importErrors.length" class="import-errors">
          <div v-for="(err, index) in importErrors" :key="index" class="error-item">
            第 {{ err.row }} 行「{{ err.field }}」：{{ err.reason }}
          </div>
        </div>

        <template v-if="preview">
          <el-alert type="success" :closable="false" class="import-summary" show-icon>
            <template #title>
              「{{ preview.fileName }}」共 {{ preview.totalCount }} 条：
              新增 {{ preview.createCount }} 条、覆盖更新 {{ preview.updateCount }} 条、警告 {{ preview.warningCount }} 条
            </template>
          </el-alert>
          <el-alert v-if="preview.routeReferenceHint" type="warning" :closable="false" class="import-summary" show-icon>
            <template #title>{{ preview.routeReferenceHint }}</template>
          </el-alert>

          <el-table :data="preview.rows" size="small" max-height="280" class="import-table">
            <el-table-column prop="row" label="行号" width="70" align="center" />
            <el-table-column prop="name" label="课程名称" min-width="180" />
            <el-table-column prop="bvid" label="BV号" width="120">
              <template #default="{ row }">{{ row.bvid || '—' }}</template>
            </el-table-column>
            <el-table-column label="时长" width="90">
              <template #default="{ row }">{{ formatDuration(row.durationMinutes) }}</template>
            </el-table-column>
            <el-table-column label="学科" min-width="150">
              <template #default="{ row }">
                <span v-if="row.subjectNames.length">{{ row.subjectNames.join('、') }}</span>
                <span v-else class="dim-text">其他学科</span>
              </template>
            </el-table-column>
            <el-table-column prop="sourceLabel" label="来源" width="70" align="center" />
            <el-table-column label="状态" width="90" align="center">
              <template #default="{ row }">
                <el-tag :type="actionTagType(row.action)" size="small">{{ row.action }}</el-tag>
              </template>
            </el-table-column>
          </el-table>

          <div v-if="preview.warnings.length" class="import-warnings">
            <div class="warnings-title">警告明细（警告行仍会照常导入）</div>
            <div v-for="warning in preview.warnings" :key="warning.row" class="warning-item">
              第 {{ warning.row }} 行：{{ warning.reason }}
            </div>
          </div>
        </template>
      </div>
      <template #footer>
        <el-button @click="importVisible = false"><el-icon><Close /></el-icon>取消</el-button>
        <el-button
          type="success"
          :loading="importing"
          :disabled="!preview"
          @click="handleConfirmImport"
        >
          <el-icon><Check /></el-icon>确认导入
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

/* ---------- 统计卡 ---------- */
.stat-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 16px;
}
.stat-card {
  display: flex;
  align-items: center;
  gap: 14px;
  background: #fff;
  border-radius: 12px;
  padding: 18px 20px;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.05);
}
.stat-icon {
  width: 48px;
  height: 48px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 22px;
  flex-shrink: 0;
}
.stat-value {
  font-size: 22px;
  font-weight: 700;
}
.stat-label {
  font-size: 13px;
  color: var(--text-secondary);
  margin-top: 2px;
}

/* ---------- 筛选栏 ---------- */
.filter-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
}
.filter-keyword {
  width: 240px;
}
.filter-select {
  width: 180px;
}
.filter-actions {
  margin-left: auto;
  display: flex;
  gap: 12px;
}

/* ---------- 表格 ---------- */
.course-cover {
  width: 150px;
  height: 84px;
  border-radius: 8px;
  object-fit: cover;
  background: #f5f7fa;
  display: flex;
  align-items: center;
  justify-content: center;
}
.cover-empty {
  color: var(--text-secondary);
  font-size: 12px;
}
.course-link {
  color: var(--color-primary);
  text-decoration: none;
}
.course-link:hover {
  text-decoration: underline;
}
.bvid-text {
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 12px;
}
.subject-tag {
  margin-right: 4px;
}
.pager {
  margin-top: 16px;
  justify-content: flex-end;
}
.form-tip {
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.6;
}

/* ---------- 批量导入 ---------- */
.import-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.import-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
}
.import-hint {
  font-size: 12px;
  color: var(--text-secondary);
}
.import-summary {
  margin: 0;
}
.import-errors {
  border: 1px solid var(--el-color-danger-light-7);
  background: var(--el-color-danger-light-9);
  border-radius: 8px;
  padding: 10px 14px;
  max-height: 160px;
  overflow: auto;
}
.error-item {
  font-size: 12px;
  color: var(--el-color-danger);
  line-height: 1.8;
}
.import-warnings {
  border: 1px solid var(--el-color-warning-light-7);
  background: var(--el-color-warning-light-9);
  border-radius: 8px;
  padding: 10px 14px;
  max-height: 120px;
  overflow: auto;
}
.warnings-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--el-color-warning);
  margin-bottom: 6px;
}
.warning-item {
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.8;
}
.dim-text {
  color: var(--text-secondary);
}
</style>
